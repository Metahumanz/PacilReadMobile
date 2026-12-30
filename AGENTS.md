# PacilReadMobile 开发与待办约定

> 本仓库架构、规范与构建命令以根目录 `CLAUDE.md` 及 `docs/book-identity-protocol.md` 为准。

## 待办（TODO）

### 1. 严格保留不可重算的未知 `bookIdentity` 哈希（对齐三端身份协议 v1）
- **背景**：桌面端（`PacilRead` `d975912`）与 Android 端已完成隔离 WebDAV 双向恢复联合验证。双方书名/作者规范化与 `sha256("${title}\n${author}")` 向量、本地书籍 ID 保留、书签跨端 `bookId` 重映射均已对齐；仅在未知旧哈希保护规则上发现 1 处实现偏差。
- **涉及位置**：
  - `app/src/main/kotlin/com/metahumanz/pacilread/storage/JsonDatabase.kt`：`canonicalReadingStatsIdentity`（约 L1701–L1707）、`readingStatsBookGroupKey`（约 L1709–L1715）、`sameReadingStatsBook`（约 L1721–L1734）
  - `app/src/test/kotlin/com/metahumanz/pacilread/storage/ReadingStatsIdentityMigrationTest.kt`
- **问题现象**：
  - `docs/book-identity-protocol.md` 与 `ReadingStatsUtils.canonicalBookIdentity` 规定：读取历史或远端统计数据时，仅当记录为空或能用 `bookTitle` / `bookAuthor` 重算出 Android 旧版 `::` 哈希（`buildLegacyAndroidBookIdentity`）时才映射到统一 key；**未知哈希应原样保留，避免同名异书误关联**。
  - 当前 `JsonDatabase.canonicalReadingStatsIdentity` 未调用 `ReadingStatsUtils.canonicalBookIdentity(...)`，只要 `titleAuthorKey` 非空就会直接用 `ReadingStatsUtils.buildBookIdentity(bookTitle, bookAuthor)` 覆盖原 `bookIdentity`，导致诸如 `"unrecognized-legacy-hash"` 这类未知哈希在经过 `normalizeIncomingReadingStatsRows` / `normalizeReadingStatsCacheLocked` 时被静默改写。
- **修复目标**：
  1. 在 `JsonDatabase.canonicalReadingStatsIdentity` 中先保留 `__legacy_total__`，对非空 `safeIdentity` 调用 `ReadingStatsUtils.canonicalBookIdentity(safeIdentity, safeTitle, safeAuthor)`（仅当为空或匹配 `buildLegacyAndroidBookIdentity` 时映射，未知哈希原样保留）。
  2. 同步核查 `readingStatsBookGroupKey` 与 `sameReadingStatsBook`：避免两个不同但均已合法/未知的 `bookIdentity` 仅凭 `titleAuthorKey` 被强行并入同一桶，确保未知哈希既不被改写也不会与已知书籍串合并。
  3. 在 `ReadingStatsIdentityMigrationTest.kt` 补充单测：构造带未知 `bookIdentity`（非 `::` 旧哈希）且包含合法 `bookTitle` / `bookAuthor` 的记录，验证经过 `normalizeIncomingReadingStatsRows` 与 `normalizeReadingStatsCacheLocked` 后仍原样保留原 `bookIdentity`、不与同书名规范记录误合并。
  4. 跑通 `./gradlew testDebugUnitTest --tests "com.metahumanz.pacilread.stats.BookIdentityProtocolTest" --tests "com.metahumanz.pacilread.storage.ReadingStatsIdentityMigrationTest" --tests "com.metahumanz.pacilread.sync.WebDavSnapshotProtocolTest" --tests "com.metahumanz.pacilread.sync.IncrementalSyncSemanticsTest"`。
