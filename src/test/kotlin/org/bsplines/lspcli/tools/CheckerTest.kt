/* Copyright (C) 2021-2025
 * Julian Valentin, Daniel Spitzer, lsp-cli-plus Development Community
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package org.bsplines.lspcli.tools

import org.bsplines.lspcli.client.Checker
import org.bsplines.lspcli.client.LspCliLanguageClient
import org.bsplines.lspcli.client.LspCliTextDocumentItem
import org.bsplines.lspcli.testtools.StderrFloodingLanguageServer
import org.bsplines.lspcli.testtools.TestTools
import org.eclipse.lsp4j.Diagnostic
import org.eclipse.lsp4j.DiagnosticSeverity
import org.eclipse.lsp4j.Position
import org.eclipse.lsp4j.Range
import org.junit.jupiter.api.assertDoesNotThrow
import org.junit.jupiter.api.assertTimeoutPreemptively
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.time.Duration
import java.util.logging.Level
import kotlin.io.path.Path
import kotlin.test.Test
import kotlin.test.assertEquals

class CheckerTest {
  @Test
  fun `check file while server floods standard error output`() {
    // The client has to read or redirect the server's standard error output. Otherwise, the
    // server blocks once the pipe is full and never publishes diagnostics, and the check never
    // ends (ltex-plus/ltex-ls-plus#231). The log level decides where the output goes, and tests
    // run with --verbose raise it for the whole JVM, so set the level it has without --verbose.
    val path = Path(TestTools.createTextFile("This is a test.", "stderr-flood.txt"))
    var client: LspCliLanguageClient? = null
    val originalLogLevel: Level? = Logging.logger.level
    Logging.setLogLevel(Level.WARNING)

    try {
      val numberOfMatches: Int =
        assertTimeoutPreemptively(Duration.ofSeconds(CHECK_TIMEOUT_SECONDS)) {
          val curClient = LspCliLanguageClient(StderrFloodingLanguageServer.getCommandLine())
          client = curClient
          Checker(curClient).check(path)
        }
      assertEquals(0, numberOfMatches)
    } finally {
      client?.languageServerProcess?.destroyForcibly()
      Logging.setLogLevel(originalLogLevel ?: Level.WARNING)
    }
  }

  @Test
  fun `check printing multi line diagnostic`() {
    val path = Path("test.tex")
    val documentText = "This is a test document.\nIt has multiple lines.\nEnd of document."
    val document = LspCliTextDocumentItem("test", "plaintext", 1, documentText)
    val diagnostic =
      Diagnostic(
        Range(Position(0, 5), Position(2, 25)),
        "Test error message",
        DiagnosticSeverity.Error,
        "source",
        "code",
      )
    val codeActionTitles = listOf("Fix this error")
    val terminalWidth = 80

    // Redirect stdout
    val originalOut = System.out
    val byteArrayOutputStream = ByteArrayOutputStream()
    val printStream = PrintStream(byteArrayOutputStream)
    System.setOut(printStream)

    try {
      assertDoesNotThrow {
        Checker.printDiagnostic(path, document, diagnostic, codeActionTitles, terminalWidth)
      }
    } finally {
      // Restore stdout
      System.setOut(originalOut)
    }
  }

  companion object {
    private const val CHECK_TIMEOUT_SECONDS = 30L
  }
}
