create table if not exists usercenter.user_account
(
    id            bigint unsigned auto_increment comment '内部用户ID'
    primary key,
    user_account  varchar(64)                                not null comment '登录账号',
    password_hash varchar(255)                               not null comment '密码哈希',
    nickname      varchar(64)                                null comment '昵称',
    avatar_url    varchar(1024)                              null comment '头像地址',
    gender        tinyint unsigned                           null comment '性别：0未知，1男，2女',
    phone         varchar(20)                                null comment '手机号',
    email         varchar(254)                               null comment '邮箱',
    email_binding_version bigint default 0                   not null comment '邮箱绑定版本',
    status        tinyint unsigned default 0                 not null comment '状态：0正常，1禁用，2注销',
    user_role     tinyint unsigned default 0                 not null comment '角色：0普通用户，1管理员，15超级管理员',
    last_login_at datetime                                   null comment '最后登录时间',
    created_at    datetime         default CURRENT_TIMESTAMP not null comment '创建时间',
    updated_at    datetime         default CURRENT_TIMESTAMP not null on update CURRENT_TIMESTAMP comment '更新时间',
    deleted_at    datetime                                   null comment '删除时间',
    constraint uk_email
    unique (email),
    constraint uk_phone
    unique (phone),
    constraint uk_user_account
    unique (user_account)
    )
    comment '用户账户表';

create index idx_status_created_at
    on usercenter.user_account (status, created_at);

