# 账号封禁设计与实现

## 目标

账号封禁属于账号状态管理。本文描述账号级封禁、解封、审计历史、临时封禁到期恢复，以及按用户失效 Redis 会话的机制。

## 当前可复用能力

`user_account.status` 当前约定：

- `0`：正常，可以登录和访问受保护接口。
- `1`：禁用，不允许登录；已登录用户再次请求时应终止 Session。
- `2`：注销，不允许登录；已登录用户再次请求时应终止 Session。

Spring Security 使用 `SecurityContext` 保存认证身份，Spring Session 将 `HttpSession` 存入 Redis。应用通过 `REDIS_HOST` 和 `REDIS_PORT` 配置 Redis 连接。登录时登记会话。每次携带登录态的请求先按内部用户 ID 对 Redis 反向索引执行 `SISMEMBER`。缺少当前 Session ID 就拒绝请求、清除 Cookie 并转到登录页，通常返回 `401/A0201`。已记录的淘汰或封禁原因仅用于选择对应提示。通过后，在账号行锁内复核成员资格、账号状态和 LRU 排名，再刷新最近访问时间。

业务封禁在事务中发布状态变化事件。事务提交成功后，监听器按不可变的内部 `userId` 从 Redis 索引查出该用户的全部会话并使其失效。直接修改数据库中的 `status` 后，已有登录会话也会在下一次请求时重新校验账号状态。

## 第一阶段返回约定

| 场景 | HTTP 状态 | 业务码 | 用户提示 |
| --- | ---: | --- | --- |
| 未登录或 Session 过期 | 401 | `A0201` | 请先登录 |
| 账号被禁用 | 403 | `A0202` | 账号已被禁用 |
| 账号已注销 | 403 | `A0203` | 账号已注销 |
| 账号状态未知 | 403 | `A0204` | 账号状态异常 |
| 设备超限被淘汰 | 401 | `A0207` | 登录设备数已达上限，此会话已下线 |
| 已登录但角色不足 | 403 | `A0205` | 当前账号无权访问该资源 |

前端收到 `A0202`、`A0203`、`A0204` 或 `A0207` 时，应清除当前用户状态并跳转登录页；收到 `A0205` 时只展示无权限提示或 403 页面，不应退出登录。

## 已实现接口

| 接口 | 权限 | 说明 |
| --- | --- | --- |
| `POST /admin/users/{userid}/ban` | 管理员、超级管理员 | 封禁账号，截止时间为空表示永久封禁 |
| `POST /admin/users/{userid}/unban` | 管理员、超级管理员 | 手动解封，解封原因必填 |
| `GET /admin/users/{userid}/ban-records` | 管理员、超级管理员 | 查询完整封禁审计历史 |

普通管理员只能操作普通用户；超级管理员可以操作普通用户和管理员。任何管理员都不能操作自己或超级管理员。路径中的 `userid` 是公开登录账号，内部用户 ID 和操作者 ID 均由后端解析或从登录态获取。

## 封禁详情

封禁原因、期限和历史保存在独立的 `user_ban_record` 表中，字段包括：

- 被封禁用户 ID。
- 封禁类型和用户可见原因。
- 内部备注。
- 开始时间和结束时间，结束时间为空表示永久封禁。
- 执行管理员 ID。
- 解除管理员、解除原因和解除时间。
- 记录状态：生效中、已解除、已到期。

`user_account.status` 继续保存当前状态，供鉴权快速判断；`user_ban_record` 保存详情和历史，不通过删除记录表示解封。

## 最小建表语句

以下 DDL 兼容当前项目使用的 MySQL 5.7。第一版只处理“整个账号禁止使用”，暂不区分发帖、评论等局部封禁。

```sql
CREATE TABLE IF NOT EXISTS `user_ban_record` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '封禁记录ID',
    `user_id` BIGINT NOT NULL COMMENT '被封禁用户ID',
    `reason` VARCHAR(500) NOT NULL COMMENT '向用户展示的封禁原因',
    `internal_remark` VARCHAR(1000) DEFAULT NULL COMMENT '仅管理员可见的内部备注',
    `start_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '封禁开始时间',
    `end_at` DATETIME DEFAULT NULL COMMENT '封禁结束时间，NULL表示永久封禁',
    `record_status` TINYINT NOT NULL DEFAULT 0 COMMENT '0生效中，1已解除，2已到期',
    `operator_id` BIGINT NOT NULL COMMENT '执行封禁的管理员ID',
    `revoked_by` BIGINT DEFAULT NULL COMMENT '解除封禁的管理员ID',
    `revoked_reason` VARCHAR(500) DEFAULT NULL COMMENT '解除封禁原因',
    `revoked_at` DATETIME DEFAULT NULL COMMENT '解除封禁时间',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_ban_user_status` (`user_id`, `record_status`),
    KEY `idx_ban_end_at` (`record_status`, `end_at`),
    KEY `idx_ban_operator` (`operator_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户封禁记录表';
```

项目启动时通过 `src/main/resources/schema.sql` 幂等创建该表。

第一版不增加外键，原因是 `user_account` 使用逻辑删除，而封禁记录属于需要长期保留的审计信息。用户和管理员是否存在由 Service 层校验。

MySQL 5.7 没有适合本场景的“只允许一条生效记录”部分唯一索引，因此下面两条约束由事务内的 Service 保证：

- 一个用户同一时间最多存在一条 `record_status = 0` 的记录。
- `end_at` 不为空时必须晚于 `start_at`。

`user_account` 暂时不需要增加封禁详情字段，继续用现有 `status = 1` 表示当前被禁用。鉴权先查用户表，只有发现 `status = 1` 时才查封禁记录，因此正常请求不会多一次封禁表查询。

## 代码位置

```text
com.lcq.usercenterbackend.user
├─ controller
│  └─ AdminUserController.java
├─ dto
│  ├─ BanUserRequestDTO.java
│  └─ UnbanUserRequestDTO.java
├─ model/do_
│  └─ UserBanRecordDO.java
├─ model/enums
│  └─ BanRecordStatusEnum.java
├─ mapper
│  └─ UserBanRecordMapper.java
├─ service
│  ├─ UserBanService.java
│  └─ impl/UserBanServiceImpl.java
└─ vo
   ├─ BanNoticeVO.java
   └─ AdminBanRecordVO.java

src/main/resources/mapper/user
└─ UserBanRecordMapper.xml
```

- `BanNoticeVO` 只包含允许普通用户看到的信息。
- `AdminBanRecordVO` 可以额外包含管理员、内部备注及解除信息。
- 管理员接口由 `AdminUserController` 提供，并由权限框架保护 `/admin/**`。

## DO 范例

```java
@Data
@TableName(value = "user_ban_record")
public class UserBanRecordDO {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @TableField(value = "user_id")
    private Long userId;

    @TableField(value = "reason")
    private String reason;

    @TableField(value = "internal_remark")
    private String internalRemark;

    @TableField(value = "start_at")
    private LocalDateTime startAt;

    @TableField(value = "end_at")
    private LocalDateTime endAt;

    @TableField(value = "record_status")
    private Integer recordStatus;

    @TableField(value = "operator_id")
    private Long operatorId;

    @TableField(value = "revoked_by")
    private Long revokedBy;

    @TableField(value = "revoked_reason")
    private String revokedReason;

    @TableField(value = "revoked_at")
    private LocalDateTime revokedAt;

    @TableField(value = "created_at")
    private LocalDateTime createdAt;

    @TableField(value = "updated_at")
    private LocalDateTime updatedAt;
}
```

```java
public interface UserBanRecordMapper extends BaseMapper<UserBanRecordDO> {

    UserBanRecordDO selectLatestActiveByUserId(
            @Param("userId") long userId,
            @Param("activeStatus") int activeStatus);

    List<UserBanRecordDO> selectHistoryByUserId(@Param("userId") long userId);

    int revokeActiveRecord(/* 记录、状态、操作者、原因及时间参数 */);

    int expireActiveRecord(/* 记录及状态参数 */);
}
```

以上自定义方法的 SQL 位于 `UserBanRecordMapper.xml`。XML 的 `namespace`
必须等于 Mapper 接口全限定名，SQL 节点的 `id` 必须等于接口方法名，
`#{...}` 参数名必须与接口上的 `@Param` 一致。`BaseMapper` 继续提供通用
的插入和按主键查询，自定义 XML 只承载需要明确 SQL 语义的封禁查询与状态迁移。

记录状态枚举：

```java
public enum BanRecordStatusEnum {
    ACTIVE(0),
    REVOKED(1),
    EXPIRED(2);

    private final int code;
}
```

## 请求与展示对象范例

管理员封禁请求：

```java
@Data
public class BanUserRequestDTO {

    @NotBlank(message = "封禁原因不能为空")
    @Size(max = 500, message = "封禁原因不能超过500个字符")
    private String reason;

    @Size(max = 1000, message = "内部备注不能超过1000个字符")
    private String internalRemark;

    // null 表示永久封禁；非 null 时必须晚于当前时间。
    private LocalDateTime endAt;
}
```

普通用户可见的封禁信息：

```java
@Data
@AllArgsConstructor
public class BanNoticeVO {
    private String reason;
    private LocalDateTime startAt;
    private LocalDateTime endAt;
    private boolean permanent;
}
```

普通用户响应中不得出现 `operatorId`、`internalRemark`、后台证据等内部信息。

## 管理员接口范例

```java
@RestController
@RequestMapping("/admin/users")
public class AdminUserBanController {

    private final UserBanService userBanService;

    public AdminUserBanController(UserBanService userBanService) {
        this.userBanService = userBanService;
    }

    @PostMapping("/{userId}/ban")
    @PreAuthorize("hasRole('ADMIN')")
    public BaseResponse<Void> banUser(
            @PathVariable Long userId,
            @Valid @RequestBody BanUserRequestDTO request) {
        Long operatorId = LoginUserContext.requireUserId();
        userBanService.banUser(operatorId, userId, request);
        return BaseResponse.success(null);
    }

    @PostMapping("/{userId}/unban")
    @PreAuthorize("hasRole('ADMIN')")
    public BaseResponse<Void> unbanUser(
            @PathVariable Long userId,
            @Valid @RequestBody UnbanUserRequestDTO request) {
        Long operatorId = LoginUserContext.requireUserId();
        userBanService.unbanUser(operatorId, userId, request.getReason());
        return BaseResponse.success(null);
    }

    @GetMapping("/{userId}/ban-records")
    @PreAuthorize("hasRole('ADMIN')")
    public BaseResponse<List<AdminBanRecordVO>> listBanRecords(
            @PathVariable Long userId) {
        return BaseResponse.success(userBanService.listBanRecords(userId));
    }
}
```

Controller 不接受前端传入的 `operatorId`，操作者必须从权限框架的当前登录身份中读取。

## Service 事务范例

下面是核心流程示意。具体查询和更新可以使用 MyBatis-Plus 的 `LambdaQueryWrapper`、`LambdaUpdateWrapper` 实现。

```java
@Transactional(rollbackFor = Exception.class)
public void banUser(Long operatorId, Long targetUserId, BanUserRequestDTO request) {
    if (operatorId.equals(targetUserId)) {
        throw new BusinessException(UserErrorCodeEnum.CANNOT_BAN_SELF);
    }

    UserAccountDO target = userAccountMapper.selectById(targetUserId);
    if (target == null) {
        throw new BusinessException(UserErrorCodeEnum.USER_NOT_FOUND);
    }
    if (request.getEndAt() != null
            && !request.getEndAt().isAfter(LocalDateTime.now())) {
        throw new BusinessException(CommonErrorCodeEnum.PARAM_ERROR,
                "封禁截止时间必须晚于当前时间");
    }
    if (findActiveBan(targetUserId) != null) {
        throw new BusinessException(UserErrorCodeEnum.USER_ALREADY_BANNED);
    }

    UserBanRecordDO record = new UserBanRecordDO();
    record.setUserId(targetUserId);
    record.setReason(request.getReason().trim());
    record.setInternalRemark(trimToNull(request.getInternalRemark()));
    record.setStartAt(LocalDateTime.now());
    record.setEndAt(request.getEndAt());
    record.setRecordStatus(BanRecordStatusEnum.ACTIVE.getCode());
    record.setOperatorId(operatorId);
    userBanRecordMapper.insert(record);

    int updated = userAccountMapper.update(
            null,
            new LambdaUpdateWrapper<UserAccountDO>()
                    .eq(UserAccountDO::getId, targetUserId)
                    .eq(UserAccountDO::getStatus, NORMAL_STATUS)
                    .set(UserAccountDO::getStatus, DISABLED_STATUS)
    );
    if (updated != 1) {
        throw new BusinessException(UserErrorCodeEnum.USER_BAN_FAILED);
    }
}
```

解封流程也必须在一个事务中完成：

```java
@Transactional(rollbackFor = Exception.class)
public void unbanUser(Long operatorId, Long targetUserId, String reason) {
    UserBanRecordDO activeBan = findActiveBan(targetUserId);
    if (activeBan == null) {
        throw new BusinessException(UserErrorCodeEnum.ACTIVE_BAN_NOT_FOUND);
    }

    int recordUpdated = userBanRecordMapper.update(
            null,
            new LambdaUpdateWrapper<UserBanRecordDO>()
                    .eq(UserBanRecordDO::getId, activeBan.getId())
                    .eq(UserBanRecordDO::getRecordStatus,
                            BanRecordStatusEnum.ACTIVE.getCode())
                    .set(UserBanRecordDO::getRecordStatus,
                            BanRecordStatusEnum.REVOKED.getCode())
                    .set(UserBanRecordDO::getRevokedBy, operatorId)
                    .set(UserBanRecordDO::getRevokedReason, reason.trim())
                    .set(UserBanRecordDO::getRevokedAt, LocalDateTime.now())
    );

    int accountUpdated = userAccountMapper.update(
            null,
            new LambdaUpdateWrapper<UserAccountDO>()
                    .eq(UserAccountDO::getId, targetUserId)
                    .eq(UserAccountDO::getStatus, DISABLED_STATUS)
                    .set(UserAccountDO::getStatus, NORMAL_STATUS)
    );

    if (recordUpdated != 1 || accountUpdated != 1) {
        throw new BusinessException(UserErrorCodeEnum.USER_UNBAN_FAILED);
    }
}
```

并发请求依靠条件更新保证只有一个请求成功；任一步骤失败，整个事务回滚。

## 登录与 Session 失效接入范例

登录时仍然先校验密码，再检查账号状态，避免利用状态提示枚举账号：

```java
if (!passwordEncoder.matches(password, user.getPasswordHash())) {
    throw new BusinessException(UserErrorCodeEnum.ACCOUNT_OR_PASSWORD_INVALID);
}

if (Integer.valueOf(DISABLED_STATUS).equals(user.getStatus())) {
    BanNoticeVO notice = userBanService.getActiveBanNotice(user.getId());
    throw new AccountBannedException(notice);
}
```

封禁或角色变更成功后发布权限变更事件：

```java
applicationEventPublisher.publishEvent(
        new UserAuthorizationChangedEvent(targetUserId)
);
```

事务提交后统一让目标用户的登录态失效：

```java
@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
public void onAuthorizationChanged(UserAuthorizationChangedEvent event) {
    userSessionService.expireAll(event.getUserId());
}
```

每个用户默认可保留两个活跃会话，上限由 `SESSION_MAX_ACTIVE` 配置。同一设备的不同浏览器可以各自持有一个会话。登录只登记会话。下一次登录态请求会读取同一用户的会话，如果超限，按请求到来之前的最后访问时间淘汰最久未用的会话。被淘汰的调用方收到 `401/A0207`，被封禁的调用方收到 `403/A0202`。Redis 使用带 TTL 的 `<namespace>:revoked:<sessionId>` 保留原因，默认 30 分钟。

如果用户表显示已禁用，但没有找到生效中的封禁记录，应记录告警并返回不带详情的 `A0202`，不能因此放行用户。

## 支持错误响应 data

当前项目的 `BaseResponse.error(...)` 会把 `data` 固定为 `null`。如果要结构化展示封禁详情，可以增加一个泛型工厂方法：

```java
public static <T> BaseResponse<T> error(
        ErrorCode errorCode,
        String message,
        T data) {
    return new BaseResponse<>(errorCode.getCode(), message, data);
}
```

封禁响应示例：

```json
{
  "code": "A0202",
  "message": "账号已被禁用",
  "data": {
    "reason": "发布违规内容",
    "startAt": "2026-09-03T10:00:00",
    "endAt": "2026-09-10T10:00:00",
    "permanent": false
  }
}
```

登录接口发现封禁时由全局异常处理器返回该结构。已有会话因封禁失效后，携带旧 Cookie 的请求在原因记录有效期内返回 `403/A0202`，响应中的 `data` 为 `null`。

## 临时封禁到期

第一版采用“请求时懒处理”：查询到生效记录后，如果 `end_at` 已经过期，就在事务中把记录改为 `EXPIRED`，把 `user_account.status` 恢复为正常，然后允许用户重新登录。

后续可以增加定时任务做批量清理，但不能只依赖定时任务，否则任务延迟会造成用户被额外封禁。

## 最小测试清单

- 普通用户不能调用封禁、解封及封禁历史接口，返回 `403/A0205`。
- 管理员可以封禁普通用户。
- 管理员不能封禁自己。
- 管理员不能重复封禁同一个用户。
- 永久封禁和临时封禁都能正确生成记录。
- 截止时间早于当前时间时拒绝请求。
- 被封禁用户无法登录，并能看到公开封禁详情。
- 已登录用户被封禁后，原 Session 立即失效，下一次受保护请求返回 `403/A0202`。
- 解封后账号恢复正常，原封禁记录仍然保留。
- 普通用户响应中不出现管理员 ID 和内部备注。

## 管理员操作约束

- 管理员不能封禁自己。
- 不允许封禁系统最后一个可用管理员。
- 封禁、解封和角色变更都要记录操作者、目标用户、原因和时间。
- 封禁与账号状态更新必须放在同一个事务中。
- 封禁成功后应让目标用户的现有登录态立即失效。
- 普通用户只能看到公开封禁原因和截止时间，不能看到内部备注及管理员信息。

## 暂不实施

- 多种范围的局部封禁，例如只禁止发帖或评论。
- 申诉流程。
- 自动风控封禁。
- 定时扫描临时封禁到期记录。

这些能力在权限框架和管理员基础接口稳定后再分阶段加入。
