# 参与贡献（Contributing to Levior）

欢迎通过 Issue 反馈 Bug、提出架构或交互建议！

## 提交规范
1. **净室原则**：请勿向本项目提交从任何其他闭源或第三方开源定位软件复制/改写的代码或资源。
2. **协议与 CLA**：提交 Pull Request 前，请仔细阅读并同意 [CLA.md](./CLA.md)。未声明同意 CLA 的 PR 将无法合并。
3. **架构约束**：
   * 请遵守多模块依赖方向（UI / Feature 层不直接依赖具体地图 SDK，仅依赖 `:core-map-api`）。
   * 新增第三方依赖需与 `AGPL-3.0-only` 兼容，且如含 `.so` 原生库必须满足 Android 15–17 的 **16 KB 内存页对齐** 要求。
   * 所有变更需在提交前通过 `./gradlew testDebugUnitTest lintDebug`。
