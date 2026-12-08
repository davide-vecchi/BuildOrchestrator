# Module BuildOrchestrator

# Changelog

## [2.4.0] - 2026-12-08


### Changed

- The program now exits with a documented code instead of always exiting `0`: `0` when every module was built and, where the Build List specifies one, deployed; `1` for a start-up/usage error; `2` for a missing or invalid Build List or configuration; `3` for a failed Initialization Command; `4` for a failed module build; `5` for a failed deployment; `6` when the run is terminated on the user's request; `7` for an unexpected error. The code and its description are printed at the end of every run and the README documents the set, so launchers and build scripts can detect a failure without parsing the output.


### Added

- Nested Build Lists: inside `[Modules]` an entry can be a reference to another Build List, written on one line as `BuildList: <path>` (case-insensitive marker, path absolute or relative to the including list's folder). The referenced list is expanded in place, so its modules are built at the point of the reference, mixed freely with module blocks, and its `[Initialization]` commands run immediately before its first module. Its `[Options]` apply only when no including list sets them, and an ineffective nested `NoPause` is reported once. The same list can be referenced only once per list, and a list that includes itself, directly or transitively, is rejected as a cycle; the same module may appear in different lists. The Build List dump shows the tree, and the journal records each module's source list and every included Build List file. Errors carry the inclusion chain and the position in each file (e.g. `parent.TXT:12 -> child.TXT:5: ...`).


### Removed


### Fixed


### Internal changes
