/* Copyright (C) 2021-2025
 * Julian Valentin, Daniel Spitzer, lsp-cli-plus Development Community
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package org.bsplines.lspcli

import org.bsplines.lspcli.testtools.TestTools
import org.bsplines.lspcli.tools.LspCliSettings
import org.junit.jupiter.api.io.TempDir
import picocli.CommandLine
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LspCliLauncherTest {
  @BeforeTest
  fun setUp() {
    /* Prevent warning message "Corrupted channel by directly writing to native stream in forked JVM 1"
    <forkCount>0</forkCount> removes the warning message, but disables jacoco code coverage checks
     */
    System.setOut(TestTools.getPrintStream())

    TestTools.downloadAndExtractLanguageServer(TestTools.getGitHubURL())
  }

  @Test
  fun testNoSpellingMistakes() {
    val testfile = TestTools.createTextFile("This is a test.", "latex-1.tex")
    val returncode =
      LspCliLauncher.run(
        arrayOf(
          "--server-command-line",
          TestTools.getExecutable(),
          "--verbose",
          testfile,
        ),
      )
    assertEquals(0, returncode)
  }

  @Test
  fun testSpellingMistakes() {
    val testfile = TestTools.createTextFile("This is an test.", "typst-1.typ")
    val returncode =
      LspCliLauncher.run(
        arrayOf(
          "--server-command-line",
          TestTools.getExecutable(),
          "--verbose",
          testfile,
        ),
      )
    assertEquals(3, returncode)
  }

  @Test
  fun testArguments() {
    val testfile = TestTools.createTextFile("This is a test.", "latex-3.tex")
    val clientConfig =
      TestTools.createTextFile(
        """{"latex": {"commands": "\\label{}"}}""",
        "config.json",
      )
    val returncode =
      LspCliLauncher.run(
        arrayOf(
          "--server-command-line",
          TestTools.getExecutable(),
          "--server-working-directory",
          TestTools.getCurrentDirectory(),
          "--client-configuration",
          clientConfig,
          "--verbose",
          "--hide-commands",
          testfile,
        ),
      )
    assertEquals(0, returncode)
  }

  @Test
  fun testWorkspaceFolderAndInitializationOptions() {
    val testfile = TestTools.createTextFile("This is a test.", "markdown-2.md")
    val initializationOptions =
      TestTools.createTextFile("""{"locale": "en"}""", "initialization-options.json")
    val returncode =
      LspCliLauncher.run(
        arrayOf(
          "--server-command-line",
          TestTools.getExecutable(),
          "--workspace-folder",
          TestTools.getCurrentDirectory(),
          "--initialization-options",
          initializationOptions,
          "--verbose",
          testfile,
        ),
      )
    assertEquals(0, returncode)
  }

  @Test
  fun testUnknownInitializationOptionsFile() {
    val testfile = TestTools.createTextFile("This is a test.", "markdown-3.md")
    val returncode =
      LspCliLauncher.run(
        arrayOf(
          "--server-command-line",
          TestTools.getExecutable(),
          "--initialization-options",
          "unknownFile.json",
          testfile,
        ),
      )
    assertEquals(1, returncode)
  }

  @Test
  fun testPathOptionDefaults(
    @TempDir tempDirPath: Path,
  ) {
    val settingsFilePath: Path =
      Files.writeString(
        tempDirPath.resolve(".lsp-cli-plus.json"),
        """{"defaultValues": {"--workspace-folder": "project", """ +
          """"--initialization-options": "options.json"}}""",
      )
    val lspCliSettings = LspCliSettings(settingsFilePath)

    // Defaults from .lsp-cli-plus.json are resolved against its directory.
    var launcher = createLauncher(lspCliSettings)
    assertEquals(tempDirPath.resolve("project"), launcher.workspaceFolderPath)
    assertEquals(tempDirPath.resolve("options.json"), launcher.initializationOptionsFilePath)

    // Command-line values override them and are taken as they are.
    launcher =
      createLauncher(
        lspCliSettings,
        "--workspace-folder=other",
        "--initialization-options=other.json",
      )
    assertEquals(Path.of("other"), launcher.workspaceFolderPath)
    assertEquals(Path.of("other.json"), launcher.initializationOptionsFilePath)

    // Without either, the client uses the current working directory and sends no options.
    launcher = createLauncher(LspCliSettings())
    assertNull(launcher.workspaceFolderPath)
    assertNull(launcher.initializationOptionsFilePath)
  }

  @Test
  fun testCheckFilesInDirectory() {
    val subdir = "test-dir"
    TestTools.createTextFile("This is a test.", "typst-2.typ", subdir)
    TestTools.createTextFile("This is a test.", "markdown-1.md", subdir)
    TestTools.createTextFile("This is a test.", "unknown-fileExtension-1.text", subdir)
    TestTools.createTextFile("This is an test.", "text-1.txt", subdir)
    val returncode =
      LspCliLauncher.run(
        arrayOf(
          "--server-command-line",
          TestTools.getExecutable(),
          "--verbose",
          TestTools.getPathtoSubDir(subdir),
        ),
      )
    assertEquals(3, returncode)
  }

  @Test
  fun testInvalidParameter() {
    val testfile = TestTools.createTextFile("This is a test.", "typst-3.typ")
    val returncode =
      LspCliLauncher.run(
        arrayOf(
          "--server-command-line",
          TestTools.getExecutable(),
          "--verbose",
          "--invalidArgument",
          testfile,
        ),
      )
    assertEquals(2, returncode)
  }

  @Test
  fun testMissingMandatoryArgument() {
    val testfile = TestTools.createTextFile("This is a test.", "typst-4.typ")
    val returncode =
      LspCliLauncher.run(
        arrayOf(
          "--verbose",
          testfile,
        ),
      )
    assertEquals(2, returncode)
  }

  @Test
  fun testUnknownFile() {
    val returncode =
      LspCliLauncher.run(
        arrayOf(
          "--server-command-line",
          TestTools.getExecutable(),
          "--verbose",
          "unknownFile.md",
        ),
      )
    assertEquals(1, returncode)
  }

  @Test
  fun testRequestHelpAndVersion() {
    var returncode =
      LspCliLauncher.run(
        arrayOf(
          "--help",
        ),
      )
    assertEquals(0, returncode)

    returncode =
      LspCliLauncher.run(
        arrayOf(
          "--version",
        ),
      )
    assertEquals(0, returncode)
  }

  private fun createLauncher(
    lspCliSettings: LspCliSettings,
    vararg arguments: String,
  ): LspCliLauncher {
    val parseResult: CommandLine.ParseResult =
      CommandLine(LspCliLauncher()).parseArgs(
        "--server-command-line=server",
        *arguments,
        "file.md",
      )
    return LspCliLauncher(parseResult, lspCliSettings)
  }
}
