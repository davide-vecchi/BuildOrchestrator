# Module BuildOrchestrator

# Changelog

## [2.3.2] - 2026-12-07


### Changed

- Update the `commons-lang3` dependency to its latest version.

- Show the module's version in the start-up messages, in the log titles and in the usage text: the application description now includes the version read through `AAppContext.getVersion`, e.g. `BuildOrchestrator v. 1.2.3 - ...` .

- Update the `dlog` dependency to its latest version.

- Update the `duserinputoutput` dependency to its latest version.

- Update the `dtest` dependency to its latest version.

- Update the `dapplication` dependency to its latest version.

- Update the `dutil` dependency to its latest version.

- Update the `dfile` dependency to its latest version.

- Update the `dparam` dependency to its latest version.

- Update the `dmaven` dependency to its latest version.


### Added


### Removed


### Fixed

- Duplicate module paths are now detected on their canonical path: the same folder written with `..` segments, a trailing separator, mixed separators, or through a junction / symbolic-link alias is rejected as a duplicate instead of being built twice, and the error names both lines and the resolved path.


### Internal changes

- Use `duser_input_output.ConsoleColor` instead of Jansi's `Ansi.Color` for the console colours; the module no longer uses Jansi directly.

- Dependencies used directly by the sources are now declared explicitly instead of arriving transitively (DLibs-0037): commons-io:commons-io and org.apache.commons:commons-lang3.

- The executable JAR manifest declares `Enable-Native-Access: ALL-UNNAMED` (JDK 24+ native-access handling).
