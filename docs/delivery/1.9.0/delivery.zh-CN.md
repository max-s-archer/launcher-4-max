# Launcher4Max 1.9.0 交付

> 语义源：英文。中文对应文档：[delivery.md](delivery.md)。
>
> 本交付正在进行。只授权迭代 41 的实现。不授权提交、推送、tag 或发布。

## 版本意图

`1.9.0` 增加当前天气，并收口 1.8.0 之后已经积累的小幅行为修正和结构整理。天气仍属于 V1 固定呈现，不是进入 V2。

## 交付级别

`Author daily-use baseline`，定义见[发布治理](../../release.zh-CN.md)。本规划不分配版本标识。

## 产品引用

- [Home 行为](../../product/surfaces/home.zh-CN.md)
- [Settings 行为](../../product/surfaces/settings.zh-CN.md)
- [Home 呈现](../../product/presentation/home.zh-CN.md)
- [Settings 呈现](../../product/presentation/settings.zh-CN.md)
- [抽屉行为](../../product/surfaces/drawer.zh-CN.md)
- [抽屉呈现](../../product/presentation/drawer.zh-CN.md)
- [隐私](../../product/features/privacy.zh-CN.md)

## 纳入范围与用户旅程

作者可以开启当前天气，在日期旁看到图标和摄氏温度，并打开所选天气应用。天气设置页显示要求的和风天气来源说明。第二个迭代记录 1.8.0 后已接受的修复，并完成本版本的最终验收，不新增其他功能。

## 排除项

- 预报、预警、空气质量和天气详情页。
- 公共代理、后端、账号系统、手动城市、地理围栏或多供应商自动切换。
- 新能力层或 `2.0.0`。
- 收尾阶段发现的新产品行为。

## 技术方案与风险

迭代 41 依赖已接受的天气契约。迭代 42 在其后进行，只能记录保持既有行为的修复。天气的剩余视觉尺寸属于呈现参数，不阻塞本次计划边界。

主要风险是定位权限处理、防止 API Key 进入公开源码或制品，以及防止收尾迭代吸收新功能。

## 纳入迭代

| 迭代 | 状态 | 更新日期 | 依据 |
| --- | --- | --- | --- |
| [迭代 41：当前天气](iteration-41-current-weather.zh-CN.md) | `In Progress` | 2026-11-30 | 作者已授权按已接受的天气契约进行生产实现。 |
| [迭代 42：修正与验收](iteration-42-corrections-acceptance.zh-CN.md) | `Planned` | 2026-11-30 | 作者要求用后续迭代收纳小修复、已完成修复和最终验收。 |

## 迭代证据与结果

### 迭代 41：当前天气

[契约](iteration-41-current-weather.zh-CN.md)。状态：`In Progress`。作者于 2026-11-30 授权实现。尚无实现证据。后续责任人：项目作者。最终作者决定：尚不适用。

### 迭代 42：修正与验收

[契约](iteration-42-corrections-acceptance.zh-CN.md)。状态：`Planned`。1.8.0 后的修复已在源码历史中，但本版本尚未验收。后续责任人：项目作者。最终作者决定：尚不适用。

## 依赖与顺序

迭代 42 依赖迭代 41 的集成结果，以及已经落地的 1.8.0 后修正。该顺序不绑定分支、终端或贡献者。

## 验证

作者在主物理设备上验收两个迭代。未执行的检查保持 `Not run`、`Unavailable` 或 `Unknown`。

## 产物与发布要求

本规划不分配 `versionName`、`versionCode`、tag 或 GitHub Release。

## 已知局限与遗留问题

- 天气的精确视觉尺寸仍为 `To be decided`。
- 更广的设备覆盖在执行前保持未知。

## 完成标准

- 两个迭代均为 `Completed` 并获得作者验收。
- 所选天气与修正边界没有未解决的重大不一致。
- 正式产物宣告前记录版本标识和验证证据。
- 实现和适用的交付文档已提交，并同步到作者指定的共享 Git 历史。

## 完成结果

尚无版本结果。截至 2026-11-30，本版本处于规划状态。
