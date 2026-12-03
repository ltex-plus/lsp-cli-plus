/* Copyright (C) 2021-2025
 * Julian Valentin, Daniel Spitzer, lsp-cli-plus Development Community
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package org.bsplines.lspcli.tools

import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals

class LspCliSettingsTest {
  @TempDir
  lateinit var tempDirPath: Path

  @Test
  fun testResolvePathAgainstSettingsFile() {
    val settingsFilePath: Path =
      Files.writeString(this.tempDirPath.resolve(".lsp-cli-plus.json"), "{}")
    val lspCliSettings = LspCliSettings(settingsFilePath)

    assertEquals(
      this.tempDirPath.resolve("options.json"),
      lspCliSettings.resolvePath("options.json"),
    )

    val absolutePath: Path = this.tempDirPath.resolve("elsewhere").toAbsolutePath()
    assertEquals(absolutePath, lspCliSettings.resolvePath(absolutePath.toString()))
  }

  @Test
  fun testResolvePathWithoutSettingsFile() {
    assertEquals(Path.of("options.json"), LspCliSettings().resolvePath("options.json"))
  }
}
