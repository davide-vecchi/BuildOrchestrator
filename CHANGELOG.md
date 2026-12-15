# Module BuildOrchestrator

# Changelog

## [2.4.1-SNAPSHOT]


### Changed

- Update the `duserinputoutput` dependency to its latest version.

- Update the `dtest` dependency to its latest version.

- Update the `dparam` dependency to its latest version.

- Update the `dfile` dependency to its latest version.

- Update the `dapplication` dependency to its latest version.

- Update the `dutil` dependency to its latest version.

- Update the `dmaven` dependency to its latest version.

- A module block's command may now also name Maven's launcher with its extension (`mvn.cmd`, `mvn.exe`) or give the quoted path to it, not only the bare `mvn`: the validation and the run now share a single rule (`MavenUtilities.isMvnCommand`), where before the parser accepted only `mvn` while the runner already handled an extension or a path.


### Added


### Removed


### Fixed

- Maven's captured output is no longer garbled when it contains non-ASCII characters. On Windows a JVM whose standard output is redirected writes it with `stdout.encoding`, which defaults to the OS ANSI code page (`Cp1252` here) and not to `file.encoding` (UTF-8 since Java 18, and it does not govern `System.out`): an accented character arrived as U+FFFD and any symbol outside that code page, such as the block character of a separator line, arrived as `?`. The `mvn` command is now issued with `-Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 -Dstyle.color=never`, which Maven forwards to the forked test JVM the test output comes from, so the whole chain writes UTF-8; the last one also stops Maven's ANSI wrapper from re-encoding the captured text to the OS code page (the output is not coloured in practice anyway, since the program captures and re-displays it). The properties are added by the program, so Build Lists need no change. The captured output is also decoded as UTF-8 explicitly instead of relying on the JVM's default charset.

- An invalid boolean value for `CaptureBuildOutput` or `ShowCapturedOutput` is now reported with the standard parameter-validation message (parameter name, value, accepted forms and configuration source) instead of only the bare parser text; both parameters are loaded through `AParams.loadBooleanParam`.


### Internal changes
