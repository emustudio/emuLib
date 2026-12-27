# emuLib
![emuLib Build](https://github.com/emustudio/emuLib/workflows/emuLib%20Build/badge.svg)
[![Maven Central](https://maven-badges.herokuapp.com/maven-central/net.emustudio/emulib/badge.svg)](https://maven-badges.herokuapp.com/maven-central/net.emustudio/emulib)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](https://www.gnu.org/licenses/gpl-3.0)

emuLib is the API between [emuStudio](https://github.com/emustudio/emuStudio), a universal emulation platform, and its
plugins. It also has helpers which plugins would otherwise have to write themselves.

## Documentation

- [How to write a plugin](docs/plugins.adoc), with a complete compiler, CPU, memory and device
- [Architecture](docs/architecture.adoc): design rules, lifecycle, threads and other things which happen at runtime
- [Migration to emuLib 13](docs/migration-13.adoc) from version 12
- [Developer documentation of emuStudio](https://www.emustudio.net/documentation/developer/introduction/)

## Usage

For Maven, use:

```xml
<dependency>
    <groupId>net.emustudio</groupId>
    <artifactId>emulib</artifactId>
    <version>13.0.0-SNAPSHOT</version>
</dependency>
```

For Gradle, use:

```groovy
implementation 'net.emustudio:emulib:13.0.0-SNAPSHOT'
```

The library needs Java 11 or newer. emuStudio provides it to plugins at runtime, so plugins must not bundle it.

Version 13 is not compatible with version 12. Until version 9.0.0, emuLib used the group `net.sf.emustudio` and
artifact `emuLib`.

## Packages

All packages are in `net.emustudio.emulib`.

| Package | Content |
| --- | --- |
| `plugin`, `plugin.compiler`, `plugin.cpu`, `plugin.memory`, `plugin.device` | Interfaces and base classes of plugins, their contexts and the descriptor `plugin.yaml` |
| `application`, `application.plugins`, `application.annotations`, `application.debugging` | Services which emuStudio offers to plugins: context pool, settings, machine control, annotations of memory addresses, debugging, console |
| `ui` | Windows, widgets and dialogs which work both in a graphical window and in a terminal |
| `io`, `io.audio`, `io.recording`, `io.cpmfs` | Intel HEX, tapes, sound, video recording, CP/M disks |
| `number` | Parsing and formatting of numbers, bit operations |
| `emulation` | Clock of the CPU, precise sleeping, locks |

## Building

Gradle needs JDK 17 or newer.

```bash
./gradlew build      # compiles and runs tests
./gradlew javadoc    # build/docs/javadoc
./gradlew doc        # docs/output
```
