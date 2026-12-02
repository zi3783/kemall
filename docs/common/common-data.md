# common-data 使用说明

`common-data` 提供数据层公共能力：MyBatis-Plus 分页拦截器、可选租户拦截器、`BasePO` 基类与 `createdAt/updatedAt` 自动填充。依赖 `common-contract`、`common-security`（租户拦截器需要从 `UserContext` 读取租户）、`spring-boot-autoconfigure`、`mybatis-plus-spring-boot3-starter`、`mybatis-plus-extension`、`mybatis-plus-jsqlparser`。

自动配置注册：

```text
com.kemall.common.data.config.CommonDataAutoConfiguration
```

## 1. CommonDataAutoConfiguration

```java
@AutoConfiguration
@ConditionalOnClass(MybatisPlusInterceptor.class)
@EnableConfigurationProperties(CommonDataProperties.class)
public class CommonDataAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public MybatisPlusInterceptor mybatisPlusInterceptor(CommonDataProperties properties) { ... }

    @Bean
    @ConditionalOnMissingBean
    public CommonMetaObjectHandler commonMetaObjectHandler() { ... }
}
```

- `@ConditionalOnClass(MybatisPlusInterceptor.class)`：classpath 没有 MyBatis-Plus 时不装配，不会强制引入数据层。
- 两个 Bean 均为 `@ConditionalOnMissingBean`：服务自定义同名类型 Bean 时，公共实现整体退让。
- `CommonDataProperties` 通过 `@EnableConfigurationProperties` 注册，前缀 `kemall.common.data`。

## 2. CommonDataProperties

前缀 `kemall.common.data`：

| 配置键 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `kemall.common.data.tenant.enabled` | boolean | `false` | 是否启用租户拦截器。默认关闭；IAM 等服务不启用 |
| `kemall.common.data.tenant.ignore-tables` | `List<String>` | 空 `ArrayList` | 不参与租户过滤的表名，精确匹配 |

```yaml
kemall:
  common:
    data:
      tenant:
        enabled: true
        ignore-tables:
          - sys_dict
          - sys_config
```

内部类 `CommonDataProperties.Tenant` 持有上述两个字段，`tenant` 字段默认初始化为 `new Tenant()`，因此不配置时 `enabled=false`、`ignoreTables=[]`。

## 3. MybatisPlusInterceptor 组成

`mybatisPlusInterceptor(CommonDataProperties)` 按以下顺序添加内部拦截器：

1. **租户拦截器**（仅当 `properties.getTenant().isEnabled()` 为 true）
2. **分页拦截器**：`new PaginationInnerInterceptor(DbType.MYSQL)`

### 3.1 租户拦截器

```java
new TenantLineInnerInterceptor(new TenantLineHandler() {
    @Override
    public Expression getTenantId() {
        Long tenantId = UserContext.currentTenantId();
        if (tenantId == null) {
            throw new BusinessException(ErrorCodes.TENANT_REQUIRED);
        }
        return new LongValue(tenantId);
    }

    @Override
    public boolean ignoreTable(String tableName) {
        return properties.getTenant().getIgnoreTables().contains(tableName);
    }
});
```

行为：

- 租户 ID 来源是 `UserContext.currentTenantId()`，即第二重 JWT 认证写入的 `LoginUser.tenantId`。
- 当前请求没有租户上下文时抛 `BusinessException(ErrorCodes.TENANT_REQUIRED)`（code 40001，HTTP 400），被 `GlobalExceptionHandler` 转为统一响应。
- 白名单接口、未认证请求若执行带租户拦截的 SQL，会得到 40001；这类服务需要把相关表加入 `ignore-tables` 或关闭租户拦截。
- `ignore-tables` 使用 `List.contains` 精确匹配表名，不支持通配符。

### 3.2 分页拦截器

- 数据库类型硬编码为 `DbType.MYSQL`。
- 无条件添加，不受任何配置控制。
- 若服务使用其他数据库，需要自行定义 `MybatisPlusInterceptor` 覆盖（此时公共租户拦截也会一并失效，需要重新添加）。

## 4. BasePO

`com.kemall.common.data.entity.BasePO`，`@Data`，实现 `Serializable`：

| 字段 | 类型 | 注解 | 说明 |
| --- | --- | --- | --- |
| `id` | `Long` | `@TableId(value = "id", type = IdType.ASSIGN_ID)` | 雪花 ID，由 MyBatis-Plus 生成 |
| `createdAt` | `LocalDateTime` | `@TableField(fill = FieldFill.INSERT)` | 插入时填充 |
| `updatedAt` | `LocalDateTime` | `@TableField(fill = FieldFill.INSERT_UPDATE)` | 插入与更新时填充 |

使用方式：

```java
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_user")
public class SysUserPO extends BasePO {
    private String username;
    private String nickname;
}
```

注意：

- `BasePO` 只包含 `id`、`createdAt`、`updatedAt`，不包含租户字段、逻辑删除字段、创建人/更新人字段。
- 子类必须显式声明 `@EqualsAndHashCode(callSuper = true)`（Lombok 默认不包含父类字段），否则相等性判断会忽略 `id`。
- `id` 类型固定为 `Long`；如需其他主键策略，不要继承 `BasePO` 或覆盖 `id` 字段。

## 5. CommonMetaObjectHandler

`com.kemall.common.data.handler.CommonMetaObjectHandler` 实现 MyBatis-Plus `MetaObjectHandler`：

```java
@Override
public void insertFill(MetaObject metaObject) {
    LocalDateTime now = LocalDateTime.now();
    strictInsertFill(metaObject, "createdAt", LocalDateTime.class, now);
    strictInsertFill(metaObject, "updatedAt", LocalDateTime.class, now);
}

@Override
public void updateFill(MetaObject metaObject) {
    strictUpdateFill(metaObject, "updatedAt", LocalDateTime.class, LocalDateTime.now());
}
```

填充规则：

| 操作 | `createdAt` | `updatedAt` |
| --- | --- | --- |
| insert | 当前时间（`LocalDateTime.now()`） | 当前时间，与 `createdAt` 同一时刻 |
| update | 不填充 | 当前时间 |

说明：

- 使用 `strictInsertFill`/`strictUpdateFill`：仅当实体存在对应属性且属性有 `FieldFill` 注解时填充，不会误填到无关实体。
- 填充的是 JVM 本地时区时间，部署时需保证容器时区正确（项目 yaml 中 JDBC 连接串使用 `serverTimezone=Asia/Shanghai`）。
- 不会填充创建人/更新人；如需记录操作人，在业务层使用 `UserContext.currentUserId()` 自行赋值。

## 6. 与 UserContext 的关系

`common-data` 依赖 `common-security`，唯一耦合点是租户拦截器读取 `UserContext.currentTenantId()`：

```text
JwtAuthenticationFilter → LoginUser.tenantId → SecurityContext + UserContext
                                              ↓
                       TenantLineInnerInterceptor.getTenantId()
```

- 租户值来自 JWT claim，不读取 `X-Tenant-Id` 请求头。
- `UserContext` 是 ThreadLocal，异步任务、线程池中执行 SQL 时拿不到租户，会抛 `TENANT_REQUIRED`。
- 定时任务、MQ 消费等无登录上下文的场景，如启用租户拦截需自行设置 `UserContext` 或把表加入 `ignore-tables`。

## 7. 接入方式

```xml
<dependency>
    <groupId>com.kemall</groupId>
    <artifactId>common-data</artifactId>
    <version>${project.version}</version>
</dependency>
```

按需开启租户拦截：

```yaml
kemall:
  common:
    data:
      tenant:
        enabled: true
        ignore-tables:
          - sys_dict
```

## 8. 常见问题

| 现象 | 原因 | 处理 |
| --- | --- | --- |
| 分页不生效，查询返回全量 | 服务自定义了 `MybatisPlusInterceptor`，公共 Bean 退让 | 在自定义拦截器中手动添加 `PaginationInnerInterceptor` |
| 报 `缺少租户上下文`（40001） | 开启租户拦截但当前请求无登录上下文，或表未忽略 | 关闭该表拦截、加入 `ignore-tables`，或确保请求已认证 |
| 租户条件未拼接到 SQL | `tenant.enabled=false`（默认） | 显式开启 `kemall.common.data.tenant.enabled` |
| 跨库使用报分页 SQL 语法错误 | 分页拦截器硬编码 `DbType.MYSQL` | 自定义 `MybatisPlusInterceptor` 指定正确 `DbType` |
| `createdAt/updatedAt` 为空 | 实体未继承 `BasePO`，或字段缺少 `FieldFill` 注解 | 继承 `BasePO` 或按同样注解声明字段 |
| 更新时 `createdAt` 被覆盖 | 手工赋值或使用了自定义填充器 | 保持 `createdAt` 仅在 insert 填充 |
| 自定义实体后 `equals` 忽略 id | Lombok 未开启 `callSuper` | 子类加 `@EqualsAndHashCode(callSuper = true)` |

## 乐观锁（OptimisticLockerInnerInterceptor）

`MybatisPlusInterceptor` 现在按以下顺序注册：

```
TenantLineInnerInterceptor（可选） → OptimisticLockerInnerInterceptor → PaginationInnerInterceptor
```

### 用法 A：标准 `@Version`（推荐用于单实体 updateById）

```java
@Data
@TableName("demo_order")
public class DemoOrderPO extends BasePO {
    @Version
    private Integer version;
}
```

调用 `mapper.updateById(po)` 时，拦截器自动改写为：

```sql
UPDATE demo_order SET ..., version = version + 1 WHERE id = ? AND version = ?
```

返回 0 行即代表版本冲突，业务层应抛出 409 类错误码。

### 用法 B：手写条件更新（需要把字段更新为 NULL 时）

`updateById` 默认 `NOT_NULL` 策略，**无法把字段更新为 NULL**。商品 SPU 需要允许清空副标题/描述，因此 `SpuRepositoryImpl#updateBasic` 使用手写 Wrapper：

```java
spuMapper.update(null, Wrappers.<ProductSpuPO>lambdaUpdate()
        .eq(ProductSpuPO::getId, spu.getId())
        .eq(ProductSpuPO::getVersion, expectedVersion)
        .set(ProductSpuPO::getSubtitle, spu.getSubtitle())   // 允许写入 null
        .set(ProductSpuPO::getVersion, expectedVersion + 1));
```

此时**不要在实体上再加 `@Version`**，否则拦截器会重复追加版本条件，导致语义混乱。

### 注意事项

- 拦截器对 `@Version` 字段生效，未标注的实体完全不受影响，存量代码零改动。
- 版本列建议 `INT UNSIGNED NOT NULL DEFAULT 0`（与 `product_spu.version` 一致）。
- 批量更新、状态变更等非乐观锁场景，可用 `setSql("version = version + 1")` 仅做版本递增。

