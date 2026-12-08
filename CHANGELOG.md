# Module BuildOrchestrator

# Changelog

## [2.4.0-SNAPSHOT]


### Changed


### Added

- Nested Build Lists: inside `[Modules]` an entry can be a reference to another Build List, written on one line as `BuildList: <path>` (case-insensitive marker, path absolute or relative to the including list's folder). The referenced list is expanded in place, so its modules are built at the point of the reference, mixed freely with module blocks, and its `[Initialization]` commands run immediately before its first module. Its `[Options]` apply only when no including list sets them, and an ineffective nested `NoPause` is reported once. The same list can be referenced only once per list, and a list that includes itself, directly or transitively, is rejected as a cycle; the same module may appear in different lists. The Build List dump shows the tree, and the journal records each module's source list and every included Build List file. Errors carry the inclusion chain and the position in each file (e.g. `parent.TXT:12 -> child.TXT:5: ...`).


### Removed


### Fixed


### Internal changes
