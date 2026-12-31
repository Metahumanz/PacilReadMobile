# PacilReadMobile 开发与待办约定

> 本仓库架构、规范与构建命令以根目录 `CLAUDE.md` 及 `docs/book-identity-protocol.md` 为准。

## 待办（TODO）

暂无未完成待办。

## 已完成

### 1. 严格保留不可重算的未知 `bookIdentity` 哈希（对齐三端身份协议 v1，v1.5.1 已修复）
- 已在 `JsonDatabase.canonicalReadingStatsIdentity` 中先保留 `__legacy_total__`，并调用 `ReadingStatsUtils.canonicalBookIdentity(safeIdentity, safeTitle, safeAuthor)` 原样保留不可重算的未知哈希。
- 已修正 `readingStatsBookGroupKey` 与 `sameReadingStatsBook`，按规范化书籍身份分桶与匹配，避免未知哈希仅凭书名/作者被误合并。
- 已在 `ReadingStatsIdentityMigrationTest.kt` 补充回归单测，并跑通身份协议与同步相关单元测试。
