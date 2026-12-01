# 邮箱注册、绑定与找回密码

注册、首次绑定和换绑都要求验证收件权。登录和找回密码使用当前绑定的邮箱。换绑后，系统保留旧收件箱的占用记录，只有原账号能再次绑定它。

## 请求流程

1. 浏览器通过 `GET /api/auth/csrf` 获取令牌。所有发码和提交请求都携带当前会话 Cookie 和 CSRF 请求头。
2. `POST /api/register/email-code` 接收 `{"email":"reader@example.com"}`。服务端预占发送配额，通过 SMTP 发信，向浏览器返回 `data.issueId`、重发冷却秒数 `data.retryAfterSeconds` 和 `data.expiresAt`。后者是 Redis 中本批验证码的到期时间（Unix 毫秒），从签发时起算。验证码只寄给收件人。发送受限时返回 HTTP 429、业务码 `A0131` 和秒数形式的 `Retry-After`。
3. 原有 `POST /api/register` 除昵称、密码、确认密码和可选自定义账号外，新增必填 `email`、`issueId` 和六位字符串 `code`。验证码过期、用尽、错误或被重发替代时返回 HTTP 400 和 `A0130`。校验成功即消费验证码，随后的数据库写入失败时需要重新取码。
4. 登录时调用原有的 `POST /api/login/account`。请求中的 `username` 可以填账号或当前绑定邮箱，`password` 填原密码。两种方式登录的是同一个用户，共享设备名额。

### 首次绑定与更换邮箱

在已登录的个人中心选择「更换邮箱」，历史无邮箱账号选择「绑定」。向 `POST /api/account/email/code` 提交 `{email, password}`，验证码寄到目标地址。再向 `POST /api/account/email` 提交 `{email, password, issueId, code}`。两个请求都验证当前密码。目标须为另一个收件箱，且没有被其他账号使用过。

后端在同一事务内登记收件箱占用、更新当前邮箱并递增绑定版本。提交前旧邮箱仍能登录和找回密码；提交后新邮箱立即生效，原邮箱会收到安全通知。旧绑定期间签发的绑定码和找回码随版本变化失效。独立清空邮箱的接口已移除。

### 忘记密码

从登录页进入「忘记密码」，向 `POST /api/password/forgot/email-code` 提交 `{email}`。格式合法且通过限流时返回 `{issueId, retryAfterSeconds, expiresAt}`，与注册和绑定邮箱的发码回执格式相同。只有符合找回条件的当前绑定邮箱才会收到验证码，页面给出统一提示。然后向 `POST /api/password/forgot/reset` 提交 `{email, issueId, code, newPassword, confirm}`。同一批次仅能重置一次，成功后旧会话全部失效，用户用新密码重新登录，并收到重置通知。

上述为浏览器请求路径。本地直连 Spring Boot 时去掉 `/api`，反向代理或开发代理负责移除这一前缀。

## Redis 中会出现什么

键的公共前缀为 `usercenter:mail:v1:`。下表的 `<emailId>`、`<mailboxId>` 和 `<ipId>` 分别是具体投递地址、收件箱标识和来源 IP 的 HMAC-SHA256 十六进制串。验证码摘要还绑定用途、投递地址标识和本次 `issueId`。

| 前缀后的键名 | 类型和示例 | 默认规则 |
| --- | --- | --- |
| `otp:<用途>:<emailId>` | Hash，含 `issueId`、`digest`、`attemptsLeft=5` | 用途取 `register`、`bind` 或 `reset`。5 分钟有效。当前这批码输错 5 次即删除，成功也立即删除 |
| `cooldown:email:<mailboxId>` | String，本次 `issueId` | 60 秒内同一收件箱只能申请一次 |
| `quota:email:<mailboxId>` | String 计数，如 `1` | 每收件箱 24 小时最多 5 次 |
| `quota:ip:<ipId>` | String 计数，如 `3` | 同一来源 IP 在 10 分钟内最多 10 次，跨邮箱累计 |
| `quota:global` | String 计数，如 `42` | 全站 24 小时默认 200 次，可调 `MAIL_GLOBAL_LIMIT` |

三个用途共用邮箱冷却和发送配额，验证码各自独立。绑定码和重置码还绑定用户 ID 与签发时的凭据状态。计数窗口从首次获准发送开始。Lua 在一次操作中检查冷却和三项配额，再写入验证码和计数。明确的 SMTP 拒收会撤销该批验证码并保留冷却和已占配额。

本地检查时使用指向测试 Redis 的已认证连接。发码后用 `redis-cli --scan --pattern 'usercenter:mail:v1:*'` 查看键名，在交互终端用 `HGETALL <完整的验证码键>` 和 `TTL <完整键名>` 检查内容与剩余秒数。注册成功后，验证码键立即消失，其余四类键继续按原 TTL 到期。

## 当前绑定与历史占用

`user_account.email` 保存当前的实际地址，保留唯一索引 `uk_email`。`user_email_claim` 按收件箱标识的 SHA-256 摘要设置主键，只记录摘要和首次占用的账号 ID。注册或换绑争用同一收件箱时，数据库只允许一个账号取得归属。软注销也保留历史占用。

个人 Gmail 收件箱的 `+标签`、用户名中的点，以及 `gmail.com` 与 `googlemail.com` 的等价写法共用占用记录和发送配额。其他域沿用去首尾空格和转小写的规则。登录、找回和邮件投递始终使用当前验证过的具体地址。

升级已有数据库时，先在目标用户中心库执行 [邮箱占用迁移 SQL](../src/main/resources/sql/20261130_email_claim.sql)，再启动新版。脚本从现有非空绑定回填占用记录。若同一收件箱已绑定多个账号，需先核对归属再重试。旧版本已经解绑且库中没有记录的地址无法回填。

## 运行配置

| 配置名 | 用途 |
| --- | --- |
| `SPRING_MAIL_HOST`、`SPRING_MAIL_PORT` | 对接项目已有的 Brevo SMTP，主机为 `smtp-relay.brevo.com`，默认端口 587，要求 STARTTLS |
| `SPRING_MAIL_USERNAME` | 邮件服务商提供的 SMTP 登录名 |
| `BREVO_SMTP_KEY` | SMTP 登录密钥 |
| `MAIL_FROM` | 服务商已验证的发信地址 |
| `MAIL_HMAC_KEY` | 用户中心独立使用的随机密钥，至少 32 字节，可用 `openssl rand -hex 32` 生成。各后端实例应使用同一值 |
| `MAIL_GLOBAL_LIMIT` | 站点发码预算，默认每天 200 次 |

生产配置沿用项目现有的 `configtree:/run/secrets/`。在后端服务的 Compose 配置中提供 SMTP 主机、登录名和发件地址，把 SMTP 密钥和 HMAC 密钥以只读 secret 挂载为 `/run/secrets/BREVO_SMTP_KEY`、`/run/secrets/MAIL_HMAC_KEY`。已有 Redis 可承载邮件键及会话键。轮换 HMAC 密钥会使当前验证码和按邮箱、IP 的冷却及计数失去关联，全站计数继续生效。

如果 Redis 给后端账号配置了键访问范围，需在已有会话规则上追加 `~usercenter:mail:v1:*`。发码和验码都会在这个前缀内执行 Lua 脚本。只测试 `PING` 无法发现邮件键的权限问题。

归档的 Nginx `00-rate-limit.conf` 仅对 `POST:/api/register` 生成注册限流键。上线这版时，可在现有的两个 `map` 内分别追加 `"POST:/api/register/email-code" $binary_remote_addr;` 和 `"POST:/api/register/email-code" "register_global";` 以复用网关规则。应用根据 `getRemoteAddr()` 限制来源 IP。按归档的代理配置，由可信入口覆盖转发头，后端仅对可信代理开放。
