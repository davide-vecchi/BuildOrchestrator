# Module BuildOrchestrator

# Changelog

## [2.4.1-SNAPSHOT]


### Changed

- Maven's output is captured and re-displayed without colour: the `mvn` command is issued with `-Dstyle.color=never`, because with colour enabled Maven re-encodes the text it captured through its ANSI wrapper, to the OS code page. Colour has no value in output that is captured, re-displayed and logged, and the log strips it anyway. The program's own messages keep their colours.

### Added


### Removed


### Fixed

- Maven's captured output is no longer garbled when it contains non-ASCII characters. On Windows a JVM whose standard output is redirected writes it with `stdout.encoding`, which defaults to the OS ANSI code page (`Cp1252` here) and not to `file.encoding` (UTF-8 since Java 18, and it does not govern `System.out`): an accented character arrived as U+FFFD and any symbol outside that code page, such as the block character of a separator line, arrived as `?`. The `mvn` command is now issued with `-Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8`, which Maven forwards to the forked test JVM the test output comes from, so the whole chain writes UTF-8; the properties are added by the program, so Build Lists need no change. The captured output is also decoded as UTF-8 explicitly instead of relying on the JVM's default charset.


### Internal changes
