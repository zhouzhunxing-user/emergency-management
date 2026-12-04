# AI 智能体开发规范 — emergency-management

> 本文档面向在本项目中工作的 AI 智能体，说明项目定位、技术栈、目录结构、编码约定与协作方式。新增功能、优化重构均以此为准。
>
> **先读什么**：项目现状、文档入口、用户硬性要求与阅读路径见 `docs/README.md`。当前五大模块已完成，端口 8080/5173，Flyway 到 V136，新增从 V137 起。

---

## 一、项目概览

应急管理后端服务，Spring Boot 3.3.5 / JDK 17 的单模块工程。当前已实现应急值守、应急资源、应急预案、应急评估与应急数据综合可视化展示五个模块，以及统一的事件中心与外部能力接入层。同级目录 `emergency-management-web` 为 Vue 3 + TypeScript 前端项目。系统认证、组织范围、角色菜单与按钮权限以 `docs/工作文档.md（第二节）` 为准。

| 组件 | 版本 |
|------|------|
| Spring Boot | 3.3.5 |
| JDK | 17 |
| MyBatis-Plus | 3.5.9（`mybatis-plus-spring-boot3-starter`） |
| dynamic-datasource | 4.3.1（`dynamic-datasource-spring-boot3-starter`） |
| Hutool | 5.8.32 |
| Lombok | 1.18.34 |
| Flyway | Boot 3.3.5 托管（`flyway-core` + `flyway-mysql`） |
| MySQL Connector/J | Boot 3.3.5 托管（8.3.x） |
| Spring Security | Boot 3.3.5 托管，JWT 无状态认证 |
| JJWT | 0.12.6（api / impl / jackson） |
| MySQL | 8.0.46（本机服务名 `MySQL80`，端口 3306，库 `emergency`） |

数据源使用 Hikari 默认连接池 + dynamic-datasource 单主库 `master`。Spring Boot 3 的注解统一使用 `jakarta.*` 包。

---

## 二、目录结构与包职责

```
com.jtzn.emergency
├── common/           # 共享契约与公共能力
│   ├── ApiResult.java       统一响应 status/msg/data/time
│   ├── constant/            Constants、HttpStatus
│   ├── entity/              BaseEntity
│   ├── page/                PageResult
│   ├── scope/               BizScope：机构范围与含下级只读校验
│   ├── file/                FileStorageService：文件落盘与读取
│   ├── attachment/          统一附件表、服务与 /emgAttachment 接口
│   ├── export/              ExcelWriter、ExcelReader、WordWriter
│   └── enums/               跨模块枚举
├── config/           # Spring 配置：MyBatisPlusConfig、AutoFillMetaObjectHandler、SecurityConfig、WebMvcConfig
├── exception/        # ServiceException、GlobalExceptionHandler
├── security/         # JWT、认证过滤器、当前登录主体、权限工具
├── system/           # 用户、机构、角色、菜单、字典与认证服务
├── dashboard/        # 值守工作台汇总
├── utils/            # 无状态工具：PageUtils、EntityUtils
├── duty/             # 应急值守
├── resource/         # 应急资源
├── plan/             # 应急预案与事件登记
├── event/            # 事件中心：处置结果、统一查询、统计服务、历史事件导入
├── integration/      # 外部能力接入层：状态、同步日志、手工导入
├── evaluation/       # 应急评估
└── visualization/    # 数据可视化：统计、分析、区域坐标、报告与报表
```

**common 与 utils 的边界**：common 放"数据契约与公共能力"（类型定义、附件、导出、机构范围），utils 放"无状态工具"（静态方法）。定义一个类型放 common，提供一个算法/转换放 utils。

**关键文件**：`EmergencyManagementApplication.java`（启动类，`@MapperScan` 覆盖各业务 mapper 包）、`common/entity/BaseEntity.java`（5 个公共审计字段）、`common/scope/BizScope.java`（机构范围与只读语义）、`common/attachment/AttachmentService.java`（统一附件）、`event/service/EventStatService.java`（统计唯一取数入口）、`visualization/service/ReportService.java`（报告生命周期）、`security/SecurityConfig.java`（JWT 安全过滤链）、`db/migration/`（Flyway 迁移，已执行脚本禁止修改）。

---

## 三、开发工作流

### 3.1 标准流程

1. 明确用户目标和交付物。
2. 读取直接相关的 Controller、Service、Entity、Mapper、配置文件；涉及业务口径时查业务资料。
3. 修改代码（默认不更新 `docs/` 等文档）。
4. 对修改过的文件执行编译检查。
5. 简要汇总修改内容与检查结果。

### 3.2 小功能最小路径

目标明确、改动范围小（字段适配、单接口调整）时：直接改目标文件 → `mvn clean compile` → 简要说明。

### 3.3 变更决策

涉及结构性调整（删包、改包路径、改命名约定）时，先给出方案对比让用户拍板。用户拍板后同步更新本文档对应章节。

---

## 四、编码规范

### 4.1 通用原则

1. **单一职责**：Controller 做请求路由和基本校验，Service 做业务逻辑和业务校验，Mapper 做数据库交互。
2. **流程自上而下**：参数校验 → 业务判断 → 数据库操作 → 返回结果。
3. **逻辑清晰**：复杂逻辑拆私有方法，方法体不超过 80 行。
4. **防御性编程**：对入参做 null/空判断，不信任前端数据。
5. **事务**：add/edit/delete 等写方法加 `@Transactional(rollbackFor = Exception.class)`。
6. **日志**：类级别用 Lombok `@Slf4j`，关键节点 `log.info()`，异常 `log.error()` 带堆栈。
7. **参数校验分层**：Controller 用 `@Valid` + Jakarta 注解管"有没有传"；Service 用 `if + throw ServiceException` 管"能不能做"。Controller 不捕获业务异常。

### 4.2 命名规范

| 元素 | 规范 | 示例 |
|------|------|------|
| 数据库业务表 | `emg_` 前缀 + snake_case | `emg_duty_record`、`emg_resource` |
| 数据库系统表 | `sys_` 前缀 + snake_case | `sys_user`、`sys_org`、`sys_dept`、`sys_role` |
| Entity | 去掉表前缀后转 PascalCase；系统表保留 `Sys` 前缀 | `DutyRecord`、`SysUser`、`SysOrg`、`SysDept` |
| Controller | `{Entity}Controller`，路径 `/emg{Entity}` | `DutyRecordController`, `/emgDutyRecord` |
| Service | `{Entity}Service` / `{Entity}ServiceImpl` | `DutyRecordService` |
| Mapper | `{Entity}Mapper extends BaseMapper<T>` | `DutyRecordMapper` |
| 请求 DTO | `{Entity}AddRequest` / `EditRequest` / `QueryRequest` | `DutyRecordAddRequest` |
| 响应 VO | `{Entity}VO` | `DutyRecordVO` |
| DTO 包 | `pojo/request/{entity}` / `pojo/response/{entity}`（按表分组） | `duty.pojo.request.dutyRecord` |

### 4.2.1 数据库表分类

1. `emg_` 表示**应急业务表**，只存放应急业务域数据，按业务模块归属，例如 `emg_duty_record`、`emg_resource`、`emg_plan`、`emg_evaluation`。
2. `sys_` 表示**平台系统表**，只存放跨业务共享的系统基础数据，例如 `sys_user`、`sys_org`、`sys_dept`、`sys_role`、`sys_menu`、`sys_user_role`、`sys_role_menu`、`sys_dict_type`、`sys_dict_data`。其中 `sys_org` 表示省厅／集团／分公司机构，`sys_dept` 表示机构内部部门；用户通过 `sys_user.org_id` 归属机构、通过 `sys_user.dept_id` 归属部门。
3. 系统表统一放在后端 `system` 包中，按 `entity`、`mapper`、`service`、`controller` 分层；系统接口路径使用 `/sysUser`、`/sysOrg`、`/sysDept` 等形式。业务模块不得把用户、机构、部门、角色等系统数据建成自己的 `emg_` 表。
4. 业务表通过系统表主键关联系统对象，例如 `emg_duty_record.owner_id` 关联当班值班员；关联字段不得复制一套用户或部门明细。`owner_id` 的业务含义仍是当班值班员，不能因关联 `sys_user` 就改成登录账号或创建人。
5. 字典、菜单、角色等平台数据使用 `sys_`；事件状态、物资类别等具体业务分类优先使用 `emg_` 业务表或业务枚举，不放入系统字典表。
6. 已有 `V1__emergency_init.sql` 不修改；新增系统表或业务表均创建新的 Flyway 增量脚本，脚本注释和表注释必须体现所属分类。
7. 机构物化路径统一存 `sys_org.org_path`，格式为 `/省厅ID/集团ID/分公司ID`，例如 `/1/2/4`；查询后代使用精确匹配当前路径或 `LIKE currentPath + '/%'`，禁止用不带分隔符的模糊前缀。
8. 角色按机构独立维护：`sys_role.org_id` 必填，`role_code` 在机构内唯一；用户只能分配所属机构的角色。上级可查看下级用户和业务数据，但除系统管理员外不得编辑、停用或删除下级数据。

### 4.3 分层模板

Controller 用 `@RestController` + `@RequestMapping`，`@Resource` 注入 Service，方法体 3-5 行：

```java
@RestController
@RequestMapping("/emgDutyRecord")
public class DutyRecordController {
    @Resource
    private DutyRecordService dutyRecordService;

    @PostMapping
    public ApiResult<Void> add(@RequestBody @Valid DutyRecordAddRequest param) {
        dutyRecordService.add(param);
        return ApiResult.ok();
    }
}
```

6 个接口形态：新增 `@PostMapping`、编辑 `@PutMapping`、详情 `@GetMapping("/{id}")`、分页 `@PostMapping("/page")`、列表 `@PostMapping("/list")`、删除 `@DeleteMapping("/{id}")`。

Service 接口继承 `IService<T>`，包含 add/edit/deleteById/findById/page/list/batchQueryAsMap（`batchQueryAsMap` 空入参返回空 Map）。ServiceImpl 继承 `ServiceImpl<Mapper, Entity>`。查询用 `LambdaQueryWrapper`，String 字段 `like`，其他 `eq`，默认按 createTime 倒序。属性转换用 `BeanUtil.copyProperties`，编辑用 `EntityUtils.ignoreNullAndBlank(param)` 做 null-safe 复制（先查库确认存在，再复制更新）。

Entity 继承 `BaseEntity`，用 `@Data` + `@NoArgsConstructor` + `@EqualsAndHashCode(callSuper = true)`，主键 `@TableId(type = IdType.AUTO)`：

```java
@TableName("emg_duty_record")
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class DutyRecord extends BaseEntity {
    /** 主键ID */
    @TableId(type = IdType.AUTO)
    private Long recordId;
}
```

Mapper 继承 MyBatis-Plus 原生 `BaseMapper<T>`；常规 CRUD 用内置方法，Mapper XML 保持空模板（仅 namespace 声明），只在复杂多表关联或长 SQL 优化时手写。

### 4.4 注释与响应

- 类、字段、方法说明统一用 `/** ... */` 块注释，字段说明写在字段上方。
- VO 必须包含 `createTime`、`updateTime`，用 `@JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")`。
- 所有 Controller 返回 `ApiResult<T>`：`ApiResult.ok()` / `ApiResult.ok(data)` / `ApiResult.failed("msg", data)`。
- 业务异常 `throw new ServiceException("描述")`，由 `GlobalExceptionHandler` 统一捕获；参数校验异常同样由全局处理器处理。

---

## 五、DDL 规范

DDL 以 Flyway 增量迁移脚本放 `src/main/resources/db/migration/`，命名 `V{n}__{描述}.sql`。新表新建迁移文件，不修改已执行过的旧脚本。

```sql
CREATE TABLE `emg_xx` (
    `xx_id`       bigint NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `xx_name`     varchar(200) DEFAULT NULL COMMENT '名称',
    `create_by`   bigint DEFAULT NULL COMMENT '创建者',
    `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`   bigint DEFAULT NULL COMMENT '更新者',
    `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`     int DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`xx_id`) USING BTREE,
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='XX表';
```

主键 bigint 自增 → Java `Long`；时间 datetime → `LocalDateTime`；金额 decimal → `BigDecimal`。公共字段为 create_by/create_time/update_by/update_time/deleted 五个，主键、字段、表都要有 COMMENT，统一加 `idx_create_time` 索引。

---

## 六、业务口径

> 功能名称、菜单名称、业务口径以业务资料《应急管理功能清单-V1.1》《应急管理业务流程与关键口径》《应急管理五模块设计手稿》为准。

1. 应急管理包含五个模块：应急值守、应急资源、应急预案、应急评估、应急数据综合可视化展示。
2. 三级组织：省厅、集团、分公司/路公司。上级只查看下级，不审核。
3. 值守闭环：记录 → 汇总 → 交接 → 指派 → 处理。
4. 记录 owner 是当班值班员（`owner_id` 为归属当班值班员 ID），不是系统账号。首期只做字段设计和基本非空校验，完整班次判定属后续迭代。
5. 来源统一五类：系统、语音、客服、巡查、手工（`source` 字段目前为 String，后续可抽枚举放 `common/enums`）。
6. 五个模块与事件中心、接入层均已实现。事件主线为：值守登记或外部推送产生事件 → 确认级别、匹配预案 → 资源保障 → 登记处置结果 → 过程再现 → 评估核定 → 报告确认归档 → 统计分析与改进转办。外部能力未接入时统一走接入层，日志如实标注模拟，不伪造外部回执。

---

## 七、前端项目约定

1. 前端项目位于同级目录 `emergency-management-web`，技术栈为 Vue 3 + TypeScript + Vite + Element Plus + Vue Router + Pinia + Axios，包管理使用 pnpm。
2. 页面通过 `src/api` 调用后端，组件不得直接使用 Axios；统一识别后端 `ApiResult.status/msg/data`，其中 `status === "200"` 为成功。
3. 后端 `emg_` 表对应业务页面和 `src/api` 业务接口；`sys_` 表对应用户、部门、角色、菜单、字典等系统管理页面和系统接口，前端不得把两类数据混在同一业务接口中。
4. 当前首期只实现应急值守信息记录，其余四个模块提供占位页，不伪造登录、权限、人员或统计数据。
5. 修改前端后执行 ESLint、`vue-tsc`、Vitest 和生产构建；涉及页面交互时必须启动服务并在浏览器验证新增、查询、编辑、删除主流程。
6. 菜单树、按钮权限点、角色和数据范围统一来自 `sys_menu`、`sys_role`、`sys_user_role`、`sys_role_menu`。前端不得硬编码完整业务菜单，后端必须在接口层再次鉴权和过滤数据。
7. 「含下级」是只读监管视图。任何写接口只能使用 JWT 当前单位，不得接受前端指定其他单位；跨单位数据只能查看。
8. 工作台、列表、按钮和详情页必须遵守 `docs/工作文档.md（第二节）`，不得用假登录、假角色、假权限或虚假统计代替真实接口。
