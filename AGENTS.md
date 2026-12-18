# 概览

这是一个面向生电与高性能服务端的 Minecraft Java 版 Fabric Carpet 附属模组，主要目标是针对 PWT 服务器的运行环境优化服务端性能（MSPT）。

## 核心红线（不可违反）

1. **严格保持原版等价性**：所有优化必须与原版行为保持一致，不得改变任何可观测的游戏行为（包括执行顺序、触发时机、判定语义、边界条件等）。如果用户需求与此冲突，必须先明确声明会改变原版行为、具体说明与原版的差异，**仅在得到用户明确同意后才可执行**。
2. **禁止猜测运行环境与联动模组**：涉及服务端环境、JDK/Gradle 配置、上游模组及联动模组（如 Lithium、Carpet 及其附属等）的版本、配置或兼容策略时，优先查询 [environment.md](environment.md)。若其中未记录，向用户询问并在用户同意后写入 `environment.md`，**不要自行猜测**。

## 技术栈与构建验证

- **目标版本**：Minecraft `26.1.2`（官方无混淆，直接使用 Mojang 命名）、Fabric Loader、Fabric Carpet、Fabric Loom、Java `25`（详见 `gradle.properties` 与 `build.gradle`）。
- **构建与测试**：修改代码后必须使用 **JDK 25** 执行 `./gradlew test build`（Windows 为 `gradlew.bat test build`），确保编译、打包与全部单元测试通过。
- **核对原版实现**：编写或修改 Mixin 前，应直接核对本地 Loom 缓存的 Minecraft JAR（如使用 `javap` 查看目标类字节码与方法签名），不要凭旧版本经验假设方法签名、字段或早退分支。

## Mixin 与代码规范

- **可组合性优先**：优先使用 MixinExtras（`@WrapOperation`、`@WrapMethod`、`@Local` 等），避免使用独占式的 `@Redirect` 或 `@Overwrite`，降低与 Lithium 及其他 Carpet 附属的冲突风险。
- **注入点严谨性**：若逻辑需要覆盖目标方法的所有退出路径（包含早退 `return`），使用 `@At("RETURN")` 而非 `@At("TAIL")`。
- **命名与接口**：Mixin 新增字段、方法及 Duck 接口成员统一使用 `pwt$` 前缀。Duck 接口作为泛型参数使用时注意编译期类型边界，不要依赖未声明的编译期接口注入。
- **服务端边界**：`fabric.mod.json` 为双端环境（`*`）时，仅面向服务端的优化必须显式区分 `isClientSide()` / `ServerLevel`，避免影响 `ClientLevel` 或在单人模式下产生跨线程读写。
- **模组冲突检测**：若某项优化与已知模组（如 Lithium）的特定模块冲突，应在 `PwtMixinPlugin` 中按上游模组真实的优先级规则检测配置，安全跳过冲突 Mixin，并在对应规则的 `Validator` 中返回 `null` 拒绝启用同时输出清晰提示。
- **底层集合细节**：操作 fastutil 等第三方集合的内部字段时注意泛型数组擦除（例如 `ObjectArrayList.a` 在运行期为 `Object[]`）。

## Carpet 规则与文档规范

- 所有规则统一定义在 `PwtCarpetSettings`，默认值为 `false`，分类包含 `PWT`。
- 只有真正用于性能优化的规则才放入 `RuleCategory.OPTIMIZATION`；调试、影子校验类规则不得归入 `OPTIMIZATION`。
- 新增、删除或调整规则时，必须同步更新：
  - `src/main/resources/assets/pwt-carpet-addition/lang/en_us.json`
  - `src/main/resources/assets/pwt-carpet-addition/lang/zh_cn.json`
  - `README.md`

## 测试与等价性验证

- 核心数据结构与算法（如空间索引、原地压缩列表、配置冲突检测等）应尽量与 Minecraft 运行时解耦，编写覆盖正常路径、边界条件、重入/异常中断以及与原版逻辑随机对比的单元测试（JUnit 5）。
- 对于复杂的服务端优化，建议提供可选的调试校验开关（注意为错误日志添加限流），用于在真实环境中比对与原版逻辑的零偏差。
