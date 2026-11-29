# iam-api 模块说明

`iam-api` 是 IAM 服务的对外契约模块，集中定义 Controller 请求/响应 DTO 与枚举，供 `iam-server` 依赖使用。本模块不包含 Controller、应用服务、领域逻辑或基础设施实现。

相关文档：

- [IAM 服务说明与接口文档](./iam-service.md)
- [公共模块说明](../common/README.md)
- [网关说明](../gateway/README.md)

## 1. 模块定位

| 项目 | 值 |
| --- | --- |
| Maven 坐标 | `com.kemall:iam-api` |
| 父模块 | `com.kemall:iam-service` |
| 版本 | 继承父模块 `1.0-SNAPSHOT` |
| 打包方式 | `jar` |
| Java 版本 | 21 |
| 直接依赖 | `common-contract`、`jakarta.validation-api` |

职责边界：

- 定义 HTTP JSON 请求体、响应体的数据结构。
- 定义跨接口共享的枚举取值。
- 通过 `jakarta.validation` 注解声明请求字段的基础校验规则。
- 不依赖 Spring Web、MyBatis、Redis、Spring Security。

`iam-api` 不定义统一响应结构、分页结构或错误码，这些来自 `common-contract`：

- `com.kemall.common.contract.result.Result`
- `com.kemall.common.contract.result.PageResult`
- `com.kemall.common.contract.result.PageQuery`
- `com.kemall.common.contract.error.ErrorCodes`

## 2. 包结构

根包：`com.kemall.iam.api`

```text
com.kemall.iam.api
├── dto
│   ├── auth        登录、Token、会话、改密、登出
│   ├── customer    消费者注册与资料
│   ├── permission  角色、权限、角色分配
│   ├── platform    平台成员
│   ├── tenancy     租户、店铺、租户成员
│   ├── user        账号注册、用户资料、身份绑定、验证码
│   └── workspace   工作空间
└── enums           账号、身份、客户端、成员、角色作用域、状态、Token、验证码场景、工作空间类型
```

模块内没有 `constant` 包；与网关、公共安全共享的常量（如 `HeaderNames`、`TokenClaimNames`、`PermissionCacheKeys`、`IamSessionKeys`）位于 `common-contract`。

## 3. DTO 清单

### 3.1 `dto.auth`（8 个）

| 类名 | 类型 | 用途 |
| --- | --- | --- |
| `LoginRequest` | 请求 | 登录：账号、账号类型、密码、客户端类型、设备信息 |
| `LoginResponse` | 响应 | 登录结果：`userInfo` + `tokenInfo` |
| `LoginUserInfo` | 响应 | 登录用户信息：用户 ID、用户名、昵称、头像、身份集合、是否需要工作空间 |
| `TokenInfo` | 响应 | Access/Refresh Token、类型、有效期 |
| `RefreshTokenRequest` | 请求 | 刷新 Token |
| `LogoutRequest` | 请求 | 登出类型，默认 `CURRENT_DEVICE` |
| `ChangePasswordRequest` | 请求 | 原密码、新密码 |
| `SessionInfo` | 响应 | 会话/设备信息，含是否为当前会话 |

### 3.2 `dto.user`（12 个）

| 类名 | 类型 | 用途 |
| --- | --- | --- |
| `RegisterRequest` | 请求 | 账号注册：用户名、密码、昵称、手机号、验证码 |
| `RegisterResponse` | 响应 | 注册结果：用户 ID、用户名 |
| `ResetPasswordRequest` | 请求 | 密码重置：账号类型、账号、验证码、新密码 |
| `SendVerificationCodeRequest` | 请求 | 发送验证码：场景、目标类型、目标 |
| `VerificationCodeResponse` | 响应 | 是否发送、调试验证码、有效期 |
| `CurrentUserInfo` | 响应 | 当前用户完整信息，含脱敏绑定身份 |
| `UserProfileInfo` | 响应 | 本人资料 |
| `PublicUserProfile` | 响应 | 他人公开资料 |
| `UpdateProfileRequest` | 请求 | 修改昵称/头像 |
| `BindIdentityRequest` | 请求 | 绑定手机号/邮箱 |
| `UnbindIdentityRequest` | 请求 | 解绑手机号/邮箱（验证码） |
| `IdentityInfo` | 响应 | 脱敏身份信息：类型、脱敏值、验证时间 |

### 3.3 `dto.customer`（2 个）

| 类名 | 类型 | 用途 |
| --- | --- | --- |
| `CustomerRegisterResponse` | 响应 | 消费者注册结果：消费者 ID、用户 ID、用户名 |
| `CustomerProfileInfo` | 响应 | 消费者资料：消费者 ID + 账号信息 |

两个类均实现 `Serializable`。

### 3.4 `dto.tenancy`（9 个）

| 类名 | 类型 | 用途 |
| --- | --- | --- |
| `CreateTenantRequest` | 请求 | 创建租户 |
| `TenantInfo` | 响应 | 租户信息 |
| `UpdateTenantStatusRequest` | 请求 | 租户状态变更 |
| `CreateShopRequest` | 请求 | 创建店铺 |
| `ShopInfo` | 响应 | 店铺信息 |
| `UpdateShopStatusRequest` | 请求 | 店铺状态变更 |
| `AddTenantMemberRequest` | 请求 | 成员加入，支持 userId 或身份二选一 |
| `TenantMemberInfo` | 响应 | 成员信息（含账号展示字段） |
| `UpdateMemberStatusRequest` | 请求 | 成员状态变更 |

### 3.5 `dto.platform`（3 个）

| 类名 | 类型 | 用途 |
| --- | --- | --- |
| `CreatePlatformMemberRequest` | 请求 | 创建平台成员，支持 userId 或身份二选一 |
| `PlatformMemberInfo` | 响应 | 平台成员信息，详情含已分配角色 |
| `UpdatePlatformMemberStatusRequest` | 请求 | 平台成员状态变更 |

### 3.6 `dto.permission`（6 个）

| 类名 | 类型 | 用途 |
| --- | --- | --- |
| `PermissionInfo` | 响应 | 权限字典项：ID、编码、名称、类型 |
| `RoleInfo` | 响应 | 角色信息 |
| `RoleDetailInfo` | 响应 | 角色详情 + 已关联权限 |
| `CurrentPermissionInfo` | 响应 | 当前工作空间权限快照：工作空间类型、角色、权限、权限编码 |
| `RolePermissionPatchRequest` | 请求 | 角色-权限增量关联，新增/移除权限编码 |
| `MemberRoleAssignRequest` | 请求 | 成员角色全量覆盖分配 |

### 3.7 `dto.workspace`（3 个）

| 类名 | 类型 | 用途 |
| --- | --- | --- |
| `WorkspaceInfo` | 响应 | 工作空间信息 |
| `SwitchWorkspaceRequest` | 请求 | 切换工作空间 |
| `SwitchWorkspaceResponse` | 响应 | 切换后的工作空间 + 新 Token |

## 4. 枚举清单

包：`com.kemall.iam.api.enums`

| 枚举 | 取值 | 用途 |
| --- | --- | --- |
| `AccountType` | `USERNAME`、`MOBILE`、`EMAIL` | 登录/密码重置的账号类型 |
| `ClientType` | `PC_WEB`、`H5`、`ANDROID`、`IOS`、`MINI_PROGRAM` | 登录客户端类型 |
| `IdentityType` | `MOBILE`、`EMAIL` | 绑定身份类型，对应 `user_identity.identity_type` |
| `LogoutType` | `CURRENT_DEVICE`、`ALL_DEVICES` | 登出范围 |
| `MemberType` | `BUYER(1)`、`STAFF(2)`、`TENANT_ADMIN(3)` | 租户/店铺成员类型，带 `code` 与 `description`，提供 `fromCode(Integer)` |
| `RoleScopeType` | `PLATFORM(0)`、`TENANT(1)`、`SHOP(2)` | 角色作用域，对应 `sys_role.scope_type`，提供 `fromCode(Integer)` |
| `ShopStatus` | `ACTIVE(1)`、`DISABLED(2)` | 店铺状态，对应 `shop.status`，提供 `fromCode(Integer)` |
| `TenantStatus` | `ACTIVE(1)`、`FROZEN(2)`、`CLOSED(3)` | 租户状态，对应 `tenant.status`，提供 `fromCode(Integer)` |
| `TokenType` | `ACCESS`、`REFRESH` | Token 用途枚举 |
| `VerificationScene` | `REGISTER`、`RESET_PASSWORD`、`BIND_IDENTITY`、`UNBIND_IDENTITY` | 验证码使用场景 |
| `WorkspaceType` | `NONE`、`TENANT`、`SHOP`、`PLATFORM` | 工作空间类型 |

说明：

- 部分响应 DTO 的状态字段仍使用 `Integer`（如 `TenantInfo.status`、`ShopInfo.status`、`TenantMemberInfo.status`、`PlatformMemberInfo.status`），对应枚举的 `code` 值（含义以代码为准）。
- `MemberType.fromCode`、`RoleScopeType.fromCode`、`ShopStatus.fromCode`、`TenantStatus.fromCode` 对无法识别的编码返回 `null`。

## 5. 版本与兼容约定

当前版本为 `1.0-SNAPSHOT`，随父模块 `iam-service` 统一发布。

据代码现状可归纳的兼容约定：

1. DTO 均为 Lombok `@Data` 类，无 `@JsonProperty` 等显式 JSON 命名；字段名即 JSON 字段名，改名属于破坏性变更。
2. 新增字段应保持可选语义；请求侧新增必填校验会破坏旧调用方，应通过新增接口或放宽校验实现。
3. 枚举按 `name()` 参与 JSON 序列化/反序列化；新增枚举值前需确认所有消费方已兼容，删除或重命名枚举值属于破坏性变更。
4. 状态类字段存在 `Integer` 与枚举并存的情况；新增状态值需同步维护对应枚举的 `code` 与 `fromCode`。
5. `iam-api` 只依赖 `common-contract` 与 `jakarta.validation-api`，不得引入 Spring、持久层或安全框架依赖，以保持契约模块独立。
6. 统一响应、分页、错误码不在本模块定义，变更需走 `common-contract` 并评估所有服务影响面。
7. 请求 DTO 的校验规则使用 `jakarta.validation` 注解（`@NotBlank`、`@NotNull`、`@Pattern`、`@Size`、`@AssertTrue`），校验失败由 `common-web` 全局异常处理统一转换为 `40000`。

## 6. 被谁依赖

当前仓库中，仅 `iam-server` 声明并依赖 `iam-api`：

```xml
<dependency>
    <groupId>com.kemall</groupId>
    <artifactId>iam-api</artifactId>
    <version>1.0-SNAPSHOT</version>
    <scope>compile</scope>
</dependency>
```

`iam-server` 的 Controller、应用服务使用 `iam-api` 中的 DTO 与枚举作为入参与出参；领域模型与基础设施实体不对外暴露。

其他服务如需复用 IAM 契约，可显式添加 `iam-api` 依赖；但当前代码中未发现其他模块引用 `com.kemall.iam.api` 包。
