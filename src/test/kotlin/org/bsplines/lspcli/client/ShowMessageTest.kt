/* Copyright (C) 2021-2025
 * Julian Valentin, Daniel Spitzer, lsp-cli-plus Development Community
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package org.bsplines.lspcli.client

import org.bsplines.lspcli.LspCliLauncher
import org.bsplines.lspcli.testtools.MessageLanguageServer
import org.bsplines.lspcli.testtools.TestTools
import org.eclipse.lsp4j.MessageType
import org.junit.jupiter.api.assertTimeoutPreemptively
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * The messages that a language server sends with `window/showMessage` are printed, and an error
 * decides the exit code. Before, they were ignored, so a file that the server could not check
 * looked like one without mistakes.
 */
class ShowMessageTest {
  @Test
  fun `error is printed and returns 1`() {
    val (exitCode: Int, errorOutput: String) = run(MessageType.Error, 0)
    assertEquals(1, exitCode)
    assertContains(errorOutput, "error: ${MessageLanguageServer.MESSAGE}")
  }

  @Test
  fun `error takes precedence over diagnostics`() {
    val (exitCode: Int, errorOutput: String) = run(MessageType.Error, 1)
    assertEquals(1, exitCode)
    assertContains(errorOutput, "error: ${MessageLanguageServer.MESSAGE}")
  }

  @Test
  fun `warning is printed and does not change the exit code`() {
    val (exitCode: Int, errorOutput: String) = run(MessageType.Warning, 0)
    assertEquals(0, exitCode)
    assertContains(errorOutput, "warning: ${MessageLanguageServer.MESSAGE}")
    assertEquals(3, run(MessageType.Warning, 1).first)
  }

  @Test
  fun `info is not printed`() {
    val (exitCode: Int, errorOutput: String) = run(MessageType.Info, 0)
    assertEquals(0, exitCode)
    assertFalse(errorOutput.contains(MessageLanguageServer.MESSAGE))
  }

  companion object {
    private const val TIMEOUT_SECONDS = 30L

    /** Returns the exit code and what was written to standard error output. */
    private fun run(
      messageType: MessageType,
      numberOfDiagnostics: Int,
    ): Pair<Int, String> {
      val serverCommandLine: String =
        MessageLanguageServer.getCommandLine(messageType, numberOfDiagnostics).joinToString(" ") {
          it.replace(" ", "\\ ")
        }
      val testFile: String = TestTools.createTextFile("This is a test.", "message.txt")
      val originalErrorOutput: PrintStream = System.err
      val errorOutput = ByteArrayOutputStream()
      System.setErr(PrintStream(errorOutput, true, Charsets.UTF_8))

      try {
        val exitCode: Int =
          assertTimeoutPreemptively(Duration.ofSeconds(TIMEOUT_SECONDS)) {
            LspCliLauncher.run(arrayOf("--server-command-line", serverCommandLine, testFile))
          }
        return Pair(exitCode, errorOutput.toString(Charsets.UTF_8))
      } finally {
        System.setErr(originalErrorOutput)
      }
    }
  }
}
