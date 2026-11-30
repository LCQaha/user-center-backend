#!/usr/bin/env bash
# 在云服务器用 sudo bash 运行；准备 Redis 配置和项目专网，不启动或重建服务。
set -euo pipefail
umask 077
if (( EUID != 0 )); then echo '请用 sudo bash prepare-redis.sh 运行' >&2; exit 1; fi
src_dir=$(cd -- "$(dirname -- "$0")" && pwd)
conf_dir=/opt/docker/redis
data_dir=/srv/redis/data
pw=/opt/secrets/usercenter/REDIS_PASSWORD

test -r "$src_dir/redis.compose.yml"
mkdir -p "$conf_dir"
work=$(mktemp -d "$conf_dir/.prepare.XXXXXX")
trap 'rm -rf -- "$work"' EXIT

# 已存在的文件只允许复用，不覆盖现有部署。
install_once() {
    local src=$1 dest=$2 mode=$3 gid=$4
    if [[ -e $dest || -L $dest ]]; then
        if ! cmp -s "$src" "$dest"; then
            echo "现有文件内容不同，请核对并合并：$dest" >&2
            return 1
        fi
    else
        install -m "$mode" -o root -g "$gid" "$src" "$dest"
    fi
}
if [[ -d $data_dir && ! -e $conf_dir/redis.conf && -n $(find "$data_dir" -mindepth 1 -maxdepth 1 -print -quit) ]]; then
    echo "已有 Redis 数据，请先核对其归属：$data_dir" >&2
    exit 1
fi
if [[ -f $conf_dir/.env ]]; then
    image=$(sed -n 's/^REDIS_IMAGE=//p' "$conf_dir/.env")
    if [[ $image != *@sha256:* ]]; then echo '现有 .env 缺少固定摘要的 REDIS_IMAGE，请先核对。' >&2; exit 1; fi
else
    docker pull redis:7.4-alpine
    image=$(docker image inspect redis:7.4-alpine --format '{{index .RepoDigests 0}}')
fi
docker image inspect "$image" >/dev/null 2>&1 || docker pull "$image"
redis_uid=$(docker run --rm --network none --entrypoint id "$image" -u redis)
redis_gid=$(docker run --rm --network none --entrypoint id "$image" -g redis)
if [[ ! -d ${pw%/*} ]]; then
    install -d -m 0700 -o root -g root "${pw%/*}"
fi
if [[ ! -e $pw ]]; then
    openssl rand -hex 32 | tr -d '\n' > "$work/password"
    install -m 0440 -o root -g 10001 "$work/password" "$pw"
fi
if [[ ! -s $pw ]]; then echo 'REDIS_PASSWORD 为空，请核对现有文件。' >&2; exit 1; fi
last_byte=$(tail -c 1 "$pw" | od -An -tu1 | tr -d ' ')
if [[ $last_byte == 10 || $last_byte == 13 ]]; then
    echo '现有 REDIS_PASSWORD 有末尾换行，请确认生产口令后统一文件字节。' >&2; exit 1
fi
# 本机 rootful Docker Compose 直接绑定 secret 文件，Java 进程 GID 为 10001。
chown root:10001 "$pw"
chmod 0440 "$pw"
digest=$(sha256sum < "$pw" | awk '{print $1}')
cat > "$work/redis.conf" <<EOF
bind 0.0.0.0
protected-mode yes
dir /data
appendonly yes
appendfsync everysec
maxmemory-policy noeviction
notify-keyspace-events Egx
user default reset on #${digest} ~* &* +@all -@admin -flushall -flushdb
EOF
printf 'REDIS_IMAGE=%s\n' "$image" > "$work/image.env"
install_once "$src_dir/redis.compose.yml" "$conf_dir/compose.yml" 0644 0
install_once "$work/redis.conf" "$conf_dir/redis.conf" 0440 "$redis_gid"
if [[ ! -e $conf_dir/.env ]]; then install -m 0600 "$work/image.env" "$conf_dir/.env"; fi
install -d -m 0750 -o "$redis_uid" -g "$redis_gid" "$data_dir"
(cd "$conf_dir" && docker compose config --quiet)
# 项目网络独立于两份 Compose，供 Redis 和用户中心后端共同引用。
network=usercenter-redis-net
if ! docker network inspect "$network" >/dev/null 2>&1; then
    docker network create --driver bridge --internal "$network" >/dev/null ||
        docker network inspect "$network" >/dev/null
fi
properties=$(docker network inspect "$network" --format '{{.Driver}} {{.Internal}}')
if [[ $properties != 'bridge true' ]]; then
    echo "已有 $network 的网络属性为 $properties，期望 bridge true。请核对后继续。" >&2
    exit 1
fi
echo "Redis 配置已准备：$conf_dir；数据目录：$data_dir"
