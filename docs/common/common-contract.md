# common-contract 契约说明

`common-contract` 是**纯 Java 契约模块**：不依赖 Spring，只依赖 `jjwt-api`（`jjwt-impl`、`jjwt-jackson` 为 runtime），因此网关（WebFlux）、业务服务、IAM 签发方都可以直接使用。模块内按包划分：

```text
com.kemall.common.contract
├── constant   HeaderNames / TokenClaimNames / PermissionCacheKeys / IamSessionKeys
├── consumer   ConsumerSpaceContext
├── enums      UserType
├── error      ErrorCode / ErrorCodeSegment / ErrorCodes / BusinessException
├── jwt        JwtClaims / JwtClaimsParser
├── result     Result / PageResult / PageQuery
└── support    PermissionCacheKeyBuilder
```

## 1. result 包

### 1.1 Result&lt;T&gt;

`com.kemall.common.contract.result.Result`，Lombok `@Data @Builder @NoArgsConstructor @AllArgsConstructor`，实现 `Serializable`。

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `code` | `Integer` | 业务码，成功固定 `200` |
| `msg` | `String` | 提示文案 |
| `data` | `T` | 业务数据，可为 null |

常量：

| 常量 | 值 |
| --- | --- |
| `Result.SUCCESS_CODE` | `200` |
| `Result.SUCCESS_MSG` | `"success"` |

静态工厂：

| 方法签名 | 生成内容 |
| --- | --- |
| `success()` | code=200，msg="success"，data=null |
| `success(T data)` | code=200，msg="success"，data=data |
| `fail(ErrorCode errorCode)` | code=errorCode.getCode()，msg=errorCode.getMessage()，data=null |
| `fail(ErrorCode errorCode, T data)` | 同上并带 data |
| `fail(Integer code, String msg)` | 自定义 code/msg |
| `fail(Integer code, String msg, T data)` | 自定义 code/msg 并带 data |

```java
return Result.success(orderDto);
return Result.fail(ErrorCodes.NOT_FOUND);
```

### 1.2 PageResult&lt;T&gt;

`@Data @Builder @NoArgsConstructor @AllArgsConstructor`，实现 `Serializable`。

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `records` | `List<T>` | 当前页数据 |
| `total` | `long` | 总条数 |
| `page` | `long` | 当前页码 |
| `size` | `long` | 每页条数 |

```java
// 唯一工厂方法，参数顺序固定
PageResult<UserDto> page = PageResult.of(records, total, page, size);
```

### 1.3 PageQuery

`record PageQuery(long page, long size)`，不可变分页参数。

| 成员 | 值/行为 |
| --- | --- |
| `DEFAULT_PAGE` | `1` |
| `DEFAULT_SIZE` | `20` |
| `MAX_SIZE` | `200` |
| `static PageQuery of(long page, long size)` | 归一化：`page = max(page, 1)`；`size <= 0` 取 `20`，否则 `min(size, 200)` |
| `long offset()` | `(page - 1) * size` |

注意：直接 `new PageQuery(0, 0)` 会绕过归一化，业务入口应使用 `PageQuery.of(...)`。

## 2. error 包

### 2.1 ErrorCode

```java
public interface ErrorCode {
    Integer getCode();
    String getMessage();
    default int httpStatus();
}
```

`httpStatus()` 默认按码段推导：取 `code / 100`，命中 `400/401/403/404/409/429/500` 时直接返回，其余返回 `400`；`code == null` 返回 `400`。服务枚举可覆盖该方法返回自定义 HTTP 状态。

### 2.2 ErrorCodeSegment

服务错误码分段常量（注意 `COMMON` 与 `TRADE` 当前值相同）：

| 常量 | 值 |
| --- | --- |
| `COMMON` | `40000` |
| `GATEWAY` | `10000` |
| `IAM` | `20000` |
| `PRODUCT` | `30000` |
| `TRADE` | `40000` |
| `PAY` | `50000` |
| `MARKETING` | `60000` |

### 2.3 ErrorCodes

通用错误码枚举，实现 `ErrorCode`：

| 枚举 | code | message | 推导 HTTP |
| --- | --- | --- | --- |
| `PARAM_INVALID` | 40000 | 参数校验失败 | 400 |
| `TENANT_REQUIRED` | 40001 | 缺少租户上下文 | 400 |
| `UNAUTHORIZED` | 40100 | 未登录或登录已过期 | 401 |
| `FORBIDDEN` | 40300 | 无访问权限 | 403 |
| `NOT_FOUND` | 40400 | 资源不存在 | 404 |
| `CONFLICT` | 40900 | 数据冲突 | 409 |
| `TOO_MANY_REQUESTS` | 42900 | 请求过于频繁 | 429 |
| `SYSTEM_ERROR` | 50000 | 系统繁忙，请稍后再试 | 500 |

业务服务应定义自己的 `ErrorCode` 枚举（建议使用对应 `ErrorCodeSegment` 段），不要修改本枚举。

### 2.4 BusinessException

`@Getter`，继承 `RuntimeException`，可被全局异常处理器统一转换为 `Result`。

| 成员 | 说明 |
| --- | --- |
| 字段 `errorCode` | `ErrorCode`，可为 null |
| 字段 `context` | `transient Map<String,Object>`，构造时包装为不可变 Map，null 转为 `Collections.emptyMap()` |
| 构造 `BusinessException(ErrorCode)` | 无上下文、无 cause |
| 构造 `BusinessException(ErrorCode, Map<String,Object>)` | 带上下文 |
| 构造 `BusinessException(ErrorCode, Throwable)` | 带 cause |
| 构造 `BusinessException(ErrorCode, Map<String,Object>, Throwable)` | 全量 |
| `Integer getCode()` | `errorCode == null` 时返回 `ErrorCodes.SYSTEM_ERROR.getCode()`（50000） |
| `int httpStatus()` | `errorCode == null` 时返回 `500`，否则委托 `errorCode.httpStatus()` |
| `boolean isExpected()` | 恒为 `true`，影响全局异常处理的日志级别（warn） |
| `getMessage()` | 来自 `super(...)`，即 `errorCode.getMessage()`；`errorCode == null` 时为 `"unknown error"` |

```java
throw new BusinessException(ErrorCodes.CONFLICT, Map.of("orderNo", orderNo));
```

## 3. constant 包

### 3.1 HeaderNames

网关注入给下游的内部请求头：

| 常量 | 值 |
| --- | --- |
| `USER_ID` | `X-User-Id` |
| `SESSION_ID` | `X-Session-Id` |
| `TENANT_ID` | `X-Tenant-Id` |
| `SHOP_ID` | `X-Shop-Id` |
| `MEMBER_ID` | `X-Member-Id` |
| `PLATFORM_MEMBER_ID` | `X-Platform-Member-Id` |

> 下游 `common-security` 目前只使用 `X-User-Id` 做交叉校验，其余头仅作为契约保留。

### 3.2 TokenClaimNames

JWT claims 字段名：

| 常量 | 值 |
| --- | --- |
| `SESSION_ID` | `sessionId` |
| `TENANT_ID` | `tenantId` |
| `SHOP_ID` | `shopId` |
| `MEMBER_ID` | `memberId` |
| `PLATFORM_MEMBER_ID` | `platformMemberId` |
| `TOKEN_PURPOSE` | `tokenPurpose` |
| `PURPOSE_ACCESS` | `ACCESS` |
| `PURPOSE_REFRESH` | `REFRESH` |

约定：`sub` 存 `userId`；`tokenPurpose` 为 `ACCESS` 的 token 才能用于访问业务接口。

### 3.3 PermissionCacheKeys

权限缓存 Redis key 契约（签发方写入、各服务读取）：

| 常量 | 值 | 说明 |
| --- | --- | --- |
| `VERSION_KEY` | `iam:perm:version` | 全局版本号，权限变更时 INCR，实现整体失效 |
| `ENTRY_PREFIX` | `iam:perm:` | 权限条目前缀 |
| `EMPTY_MARK` | `-` | 空权限集占位，与"未缓存"区分 |
| `DEFAULT_VERSION` | `0` | 版本号不存在时的兜底 |

物理 key 结构：`iam:perm:{version}:{cacheKey}`，value 为权限编码 CSV。

### 3.4 IamSessionKeys

IAM 与网关共用的会话 key 契约：

| 成员 | 结果 |
| --- | --- |
| `SESSION_PREFIX` | `iam:session:` |
| `USER_SESSIONS_PREFIX` | `iam:user:sessions:` |
| `CONSUMER_SPACE_PREFIX` | `iam:consumer:space:` |
| `sessionKey(String sessionId)` | `iam:session:{sessionId}` |
| `userSessionsKey(Long userId)` | `iam:user:sessions:{userId}` |
| `consumerSpaceKey(String sessionId)` | `iam:consumer:space:{sessionId}` |

### 3.5 ConsumerSpaceContext

消费者空间上下文契约（`com.kemall.common.contract.consumer.ConsumerSpaceContext`），IAM 写侧与下游读侧共用的 Redis JSON 结构，纯 Lombok POJO（本模块无 Jackson 注解依赖）。

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `sessionId` | `String` | 关联会话 ID |
| `userId` | `Long` | 登录用户 ID（sys_user.id） |
| `customerId` | `Long` | 消费者 ID（customer.id） |
| `tenantId` | `Long` | 租户 ID |
| `shopId` | `Long` | 店铺 ID |
| `tenantName` | `String` | 租户名称（切换时快照） |
| `shopName` | `String` | 店铺名称（切换时快照） |
| `switchedAt` | `LocalDateTime` | 切换时间 |

协议约定：

1. **独立于管理员工作空间协议**：不进入 JWT claims，仅存 Redis，写入方为 IAM（`/v1/customer/space/switch`）。
2. **失效语义**：上下文与会话一一关联，会话过期或被撤销后上下文即不可用；读取方必须先校验 `iam:session:{sessionId}` 存在且未撤销（fail-close）。
3. **TTL**：写入时取 `kemall.security.jwt.refresh-expiration`（7 天），每次切换重置；会话撤销后的孤儿 key 靠 TTL 自然过期。
4. **JSON 时间格式**：`yyyy-MM-dd HH:mm:ss`（common-web 全局 `LocalDateTime` 序列化配置，写入方与读取方一致）。
5. **读取侧**：下游服务通过 `common-security` 的 `UserContext.consumerSpace()` / `requiredConsumerSpace()` 懒加载读取，首次访问才走 Redis（2 次 GET：会话 + 上下文），同请求内只加载一次；详见 [common-security](./common-security.md) 11.3。

## 4. support 包

### 4.1 PermissionCacheKeyBuilder

签发方与各服务共用的 key 构造器，避免 key 漂移。

```java
public static String cacheKey(String sessionId, Long tenantId, Long shopId,
                              Long memberId, Long platformMemberId);
public static String entryKey(String version, String cacheKey);
```

`cacheKey` 输出逻辑 key：`sessionId:workspace:tenantId:memberId:platformMemberId`，空值输出空串。

workspace 推导规则（与签发方 `PermissionScopeFactory` 一致，按顺序短路）：

1. `platformMemberId != null` → `PLATFORM`，此时 `tenantId` 记 `0`，`memberId` 记空；
2. 否则 `shopId != null && shopId > 0` → `SHOP`；
3. 否则 `tenantId != null` → `TENANT`；
4. 否则 → `NONE`，三个维度均为空。

示例：

| 入参 | cacheKey |
| --- | --- |
| `("s1", 10L, 5L, 100L, null)` | `s1:SHOP:10:100:` |
| `("s1", 10L, null, 100L, null)` | `s1:TENANT:10:100:` |
| `("s1", 10L, 5L, 100L, 7L)` | `s1:PLATFORM:0::7` |
| `("s1", null, null, null, null)` | `s1:NONE:::` |

`entryKey("3", "s1:SHOP:10:100:")` → `iam:perm:3:s1:SHOP:10:100:`。

## 5. jwt 包

### 5.1 JwtClaims

`@Getter @Builder`，验签后的载荷模型，不绑定 Spring Security：

| 字段 | 类型 | 来源 |
| --- | --- | --- |
| `userId` | `Long` | `sub` |
| `sessionId` | `String` | `sessionId` |
| `tenantId` | `Long` | `tenantId` |
| `shopId` | `Long` | `shopId` |
| `memberId` | `Long` | `memberId` |
| `platformMemberId` | `Long` | `platformMemberId` |
| `tokenPurpose` | `String` | `tokenPurpose`（`ACCESS` / `REFRESH`） |

### 5.2 JwtClaimsParser

纯 Java 验签原语，网关、`common-security`、签发方共用。

构造：`JwtClaimsParser(String base64Secret, String issuer, String audience)`

- `base64Secret` 为 null 或空白 → 抛 `IllegalStateException("jwt secret 未配置")`；
- 使用 `Decoders.BASE64.decode` + `Keys.hmacShaKeyFor` 生成 `SecretKey`，因此密钥必须是合法 Base64 且满足 HS256 最小长度（32 字节）。

`JwtClaims parse(String token)` 行为：

1. 复用构造期构建好的 `JwtParser`（`Jwts.parser().verifyWith(secretKey).requireIssuer(issuer).requireAudience(audience).build()`，不可变且线程安全）验签；
2. 校验签名、过期时间、`iss`、`aud`；
3. 提取 claims 并转换为 `JwtClaims`，数字型或字符串型数值均可转 `Long`。

异常：

| 场景 | 异常 |
| --- | --- |
| 密钥未配置 | `IllegalStateException` |
| 签名错误 / token 过期 / iss 或 aud 不匹配 / 格式非法 | jjwt 的 `JwtException` 子类 |
| claims 数值无法转换为 `Long` | `NumberFormatException`（`IllegalArgumentException` 子类） |

**不校验 `tokenPurpose`**，access/refresh 都能解析；用途由调用方判定。

```java
JwtClaimsParser parser = new JwtClaimsParser(secret, "iam", "kemall-api");
JwtClaims claims = parser.parse(token);
if (!TokenClaimNames.PURPOSE_ACCESS.equals(claims.getTokenPurpose())) {
    throw new BusinessException(ErrorCodes.UNAUTHORIZED);
}
```

## 6. enums 包

### 6.1 UserType

登录账号身份类型：

| 枚举 | 含义 |
| --- | --- |
| `CUSTOMER` | C 端用户 |
| `TENANT_MEMBER` | 租户成员 |
| `PLATFORM_MEMBER` | 平台成员 |

## 7. 使用边界

- 本模块不会注册任何 Spring Bean，引入即用，无需自动配置。
- 本模块不放业务常量（如订单状态），业务枚举请放在各服务自己的 api 模块。
- 修改任何常量（header、claim、Redis key）都属于跨服务契约变更，必须同步网关、IAM 与所有下游服务。

## 8. 摘要工具 Digests

位置：`com.kemall.common.contract.util.Digests`。纯静态方法、零依赖、不注册 Bean，可在任何模块（含网关、定时任务、离线脚本）使用。

| 方法 | 说明 |
| --- | --- |
| `sha256Hex(String text)` | 以 UTF-8 编码计算 SHA-256，返回 64 位小写十六进制；`null` 按空串处理 |
| `sha256Hex(byte[] bytes)` | 字节数组版本 |

典型用途：

- 商品 SKU 规格组合哈希（`product-service` 的 `SpecHashCalculator` 已改为委托本类）
- 内容指纹、幂等键、外部报文签名原文摘要

使用约束：

1. **摘要输入必须先规范化**。例如规格组合需先按 key 排序序列化为紧凑 JSON，再计算哈希；否则语义相同但序列化不同会得到不同哈希。
2. 返回值为小写十六进制，数据库列建议 `VARCHAR(64)`，唯一索引可直接建在该列上。
3. 不要用于密码存储（应使用 BCrypt/Argon2）。

## 9. 通用错误码补充

| 错误码 | 值 | 触发场景 |
| --- | --- | --- |
| `SHOP_REQUIRED` | 40002 | 需要店铺工作空间但当前上下文缺少 `tenantId/shopId`，由 `WorkspaceContexts.requireShop()` 抛出 |
| `CONSUMER_SPACE_REQUIRED` | 40003 | 需要消费者空间上下文（当前店铺）但缺失或已失效，由 `UserContext.requiredConsumerSpace()` 抛出 |

业务模块若需要自己的错误码（例如商品服务 30066/30104），应使用 `WorkspaceContexts.currentShop()` 自行 `orElseThrow`，而不是直接调用 `requireShop()`。

