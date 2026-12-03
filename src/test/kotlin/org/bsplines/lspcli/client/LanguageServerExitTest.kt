/* Copyright (C) 2021-2025
 * Julian Valentin, Daniel Spitzer, lsp-cli-plus Development Community
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package org.bsplines.lspcli.client

import org.bsplines.lspcli.LspCliLauncher
import org.bsplines.lspcli.testtools.ExitingLanguageServer
import org.bsplines.lspcli.testtools.ExitingLanguageServer.ExitPoint
import org.bsplines.lspcli.testtools.TestTools
import org.junit.jupiter.api.assertTimeoutPreemptively
import java.nio.file.Path
import java.time.Duration
import java.util.concurrent.ExecutionException
import kotlin.io.path.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

/**
 * The client stops waiting for a language server whose process ends, wherever it waits for the
 * server. Before, each of these waits never ended.
 */
class LanguageServerExitTest {
  @Test
  fun `initialize fails when the server exits on start`() {
    val exception: ExecutionException =
      assertTimeoutPreemptively(Duration.ofSeconds(TIMEOUT_SECONDS)) {
        assertFailsWith<ExecutionException> {
          LspCliLanguageClient(ExitingLanguageServer.getCommandLine(ExitPoint.Start))
        }
      }
    assertExitedWithExitCode(exception.cause)
  }

  @Test
  fun `check fails when the server exits before publishing diagnostics`() {
    val exception: Throwable = checkUntilServerExits(ExitPoint.DidOpen)
    assertExitedWithExitCode(exception)
  }

  @Test
  fun `check fails when the server exits before answering a code action request`() {
    val exception: Throwable = checkUntilServerExits(ExitPoint.CodeAction)
    assertIs<ExecutionException>(exception)
    assertExitedWithExitCode(exception.cause)
  }

  @Test
  fun `launcher returns an error when the server exits`() {
    val serverCommandLine: String =
      ExitingLanguageServer.getCommandLine(ExitPoint.DidOpen).joinToString(" ") {
        it.replace(" ", "\\ ")
      }
    val returnCode: Int =
      assertTimeoutPreemptively(Duration.ofSeconds(TIMEOUT_SECONDS)) {
        LspCliLauncher.run(arrayOf("--server-command-line", serverCommandLine, createTestFile()))
      }
    assertEquals(1, returnCode)
  }

  companion object {
    private const val TIMEOUT_SECONDS = 30L

    private fun createTestFile(): String = TestTools.createTextFile("This is a test.", "exit.txt")

    private fun checkUntilServerExits(exitPoint: ExitPoint): Throwable {
      val path: Path = Path(createTestFile())
      var client: LspCliLanguageClient? = null

      try {
        return assertTimeoutPreemptively(Duration.ofSeconds(TIMEOUT_SECONDS)) {
          val curClient = LspCliLanguageClient(ExitingLanguageServer.getCommandLine(exitPoint))
          client = curClient
          assertFailsWith<Exception> { Checker(curClient).check(path) }
        }
      } finally {
        client?.languageServerProcess?.destroyForcibly()
      }
    }

    private fun assertExitedWithExitCode(exception: Throwable?) {
      assertIs<LanguageServerExitedException>(exception)
      assertEquals(ExitingLanguageServer.EXIT_CODE, exception.exitCode)
    }
  }
}
