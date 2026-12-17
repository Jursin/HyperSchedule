# 贡献指南

## 报告错误

对于可复现的错误，请使用 [GitHub Issues](https://github.com/Jursin/HyperSchedule/issues)。对于一般性问题、兼容性讨论，建议使用 [GitHub Discussions](https://github.com/Jursin/HyperSchedule/discussions)。

请尽可能先在**最新的 Pre-release 或 CI 构建**上复现，因为该错误可能已经被修复。

## 建议功能

对于早期想法或开放式的设计讨论，请使用 [GitHub Discussions](https://github.com/Jursin/HyperSchedule/discussions)。当功能请求足够具体、便于跟踪时，再打开 [GitHub Issues](https://github.com/Jursin/HyperSchedule/issues)。

## 提交代码

复刻本仓库，进行修改，然后打开 [Pull Request](https://github.com/Jursin/HyperSchedule/pulls)。

**请注意：**

- 清楚地描述您的更改做了什么以及解决了什么问题。
- 在描述中注明测试所用的设备与系统及版本。
- 遵循现有的代码风格和项目约定。
- 提交前运行 `./gradlew testDebugUnitTest` 和 `./gradlew lintDebug` 确保通过测试。
- 提交前确保项目能够成功构建。
- 提交前使用 Android Studio 格式化代码并优化导入。