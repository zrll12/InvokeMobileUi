# 阶段 0 · InvokeAI 服务端基线

## 实例与认证

2026-12-07 核实了本机 Invoke Community Edition。服务从同机回环地址 `http://127.0.0.1:9090` 可达，`GET /api/v1/app/version` 返回 InvokeAI **7.0.0**。OpenAPI 的 `info.version` 是接口元数据中的 `1.0.0`，客户端的兼容判断应读取版本端点。

该实例启用了多用户模式，管理员初始化已完成。未登录时，连接探测和认证状态端点返回 200，用户、项目、模型、画板、图片列表和队列接口返回 401。通过 `POST /api/v1/auth/login` 登录后，业务 API 使用 Bearer 令牌。 [InvokeAI 多用户 API 文档](https://invoke-ai.github.io/InvokeAI-7/configuration/multi-user-mode/api-guide/)

## 接口和数据范围

以下接口来自本机 OpenAPI，并已用登录后的 API 请求核对核心流程。

| 用途 | 接口及相应约束 |
| --- | --- |
| 连接与认证 | `GET /api/v1/app/version`、`GET /api/v1/auth/status`、`POST /api/v1/auth/login`、`GET /api/v1/auth/me` |
| 模型选择 | `GET /api/v2/models/?model_type=main` 读取服务器已登记的主模型。根据模型记录中的架构字段和已验证的生成图决定可用选项。 |
| 项目与画板 | `GET /api/v1/projects/` 列出项目。`GET /api/v1/projects/{project_id}` 提供项目与收件箱画板的关联，`GET /api/v1/projects/{project_id}/board-snapshot` 提供该项目的画板快照。 |
| 分页图库 | `GET /api/v1/images/?board_id=…&offset=0&limit=…` 按画板分页。画板需来自当前项目，避免将当前账号可见的其他项目内容混入。 |
| 提交与恢复 | `POST /api/v1/queue/default/enqueue_batch`。在 `batch` 中设置所选 `project_id`，同时指定生成图中的目标画板。请求可带 `idempotency_key`。提交超时后，用 `GET /api/v1/queue/default/enqueue_batch/receipt?idempotency_key=…` 查询回执。两次成功提交的回执均返回了原任务 ID。 |
| 任务详情 | `GET /api/v1/queue/default/i/{item_id}`。客户端按服务连接和项目保存已提交的 ID，轮询这些任务；公共队列状态用于显示运行概况。 |
| 结果与媒体 | 在终态任务的 `session.results` 中解析图片引用，再请求 `GET /api/v1/images/i/{image_name}/thumbnail` 和 `/full`。本次两条媒体请求都使用相同的 Bearer 令牌并返回 200。图库 DTO 中的 URL 是相对路径，客户端按当前服务地址解析。 |

首版兼容目标为这台 7.0.0 实例及其已核实的接口。图库与任务围绕选中项目显示，生成输出落在该项目的画板。手机访问时使用可达的服务器地址，`127.0.0.1` 只用于本机核验。 [InvokeAI 7 项目说明](https://invoke.ai/releases/version/invokeai-7-0-0/) · [工作流执行 API](https://github.com/invoke-ai/InvokeAI/blob/main/docs/src/content/docs/development/Guides/workflow-api.mdx)

## 已登记模型

| 类别 | 实例中的模型 | 本阶段验证范围 |
| --- | --- | --- |
| 主模型 | `z_image_turbo_bf16`（Z-Image Turbo，checkpoint） | 已完成 512 × 512 文生图 |
| 主模型 | `Krea2  anime UWU V2`（Krea 2 Turbo，checkpoint） | 已列出，可用性等另一条生成图实测 |
| Z-Image 组件 | `ae`（FLUX VAE）、`qwen_3_4b`（Qwen3 4B 编码器） | 两者均已用于成功生成 |

模型列表另外含有两个 Z-Image LoRA、一个 Qwen3 VL 编码器和一个 Anima VAE。此次成功的 Z-Image 图没有应用 LoRA。首次文生图任务因为 checkpoint 的图遗漏独立 VAE，在模型加载阶段失败。补全 VAE 与 Qwen3 4B 后，使用同一模型完成了生成。这个检查适合放在生成前，避免任务入队后才因缺少组件而失败。

## 验收结果

| 检查 | 实测结果 |
| --- | --- |
| 版本与认证 | InvokeAI 7.0.0；匿名请求业务 API 返回 401；登录后 `GET /api/v1/auth/me` 返回 200 |
| 无模型任务 | 任务 **17**，观察到 `in_progress → completed`，`session.results` 返回 `integer_output`，值为 5 |
| 文生图任务 | 任务 **19**，观察到 `in_progress → completed`，返回一个 512 × 512 的 `image_output` |
| 项目范围 | 在专用的 `InvokeMobileUi Phase 0` 项目里提交生成。任务与图片 DTO 都指向该项目，图库分页和项目画板快照都返回了这张图片 |
| 缩略图 | HTTP 200，256 × 256，WebP |
| 原图 | HTTP 200，512 × 512，PNG |

## 脱敏样本

- [openapi.json.gz](fixtures/invokeai/7.0.0/openapi.json.gz) 是本机 `/openapi.json` 的完整快照。可用 `gzip -dc docs/fixtures/invokeai/7.0.0/openapi.json.gz` 读取。
- [connection.json](fixtures/invokeai/7.0.0/connection.json)、[models.json](fixtures/invokeai/7.0.0/models.json)、[projects.json](fixtures/invokeai/7.0.0/projects.json)、[project-boards.json](fixtures/invokeai/7.0.0/project-boards.json) 和 [images-page.json](fixtures/invokeai/7.0.0/images-page.json) 保留客户端需要的响应字段。
- [最小图请求](fixtures/invokeai/7.0.0/enqueue-add.request.json) 和 [最小图队列](fixtures/invokeai/7.0.0/add-queue.json) 展示无模型任务的提交、回执和结果。
- [文生图请求](fixtures/invokeai/7.0.0/enqueue-text-to-image.request.json) 和 [文生图队列](fixtures/invokeai/7.0.0/image-queue.json) 展示同一项目中 Z-Image 的入队和图片结果。运行请求样本前需替换项目、画板和模型标识，并新生成幂等键。队列结果以执行节点 ID 为键，可通过 `prepared_source_mapping` 对回生成图中的节点 ID。
- [模型能力样本](fixtures/invokeai/7.0.0/generation-capabilities.json) 是官方 7.0.0 架构能力测试表中 Krea 2、Z-Image 和 SDXL 的条目，供原生生成表单的编译回归使用。
- [媒体下载记录](fixtures/invokeai/7.0.0/media.json) 记录响应类型、尺寸、长度及校验值；另附[缩略图](fixtures/invokeai/7.0.0/sample-thumbnail.webp)和[原图](fixtures/invokeai/7.0.0/sample-full.png)的去元数据样本。

响应样本省略了账号资料和内部执行字段，实例的 ID、日期和模型散列值已替换为稳定占位值。表中的任务编号是实际服务端编号，样本使用独立的测试编号。
