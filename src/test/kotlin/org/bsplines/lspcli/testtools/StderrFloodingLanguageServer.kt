/* Copyright (C) 2021-2025
 * Julian Valentin, Daniel Spitzer, lsp-cli-plus Development Community
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package org.bsplines.lspcli.testtools

import org.eclipse.lsp4j.DidChangeConfigurationParams
import org.eclipse.lsp4j.DidChangeTextDocumentParams
import org.eclipse.lsp4j.DidChangeWatchedFilesParams
import org.eclipse.lsp4j.DidCloseTextDocumentParams
import org.eclipse.lsp4j.DidOpenTextDocumentParams
import org.eclipse.lsp4j.DidSaveTextDocumentParams
import org.eclipse.lsp4j.InitializeParams
import org.eclipse.lsp4j.InitializeResult
import org.eclipse.lsp4j.PublishDiagnosticsParams
import org.eclipse.lsp4j.ServerCapabilities
import org.eclipse.lsp4j.launch.LSPLauncher
import org.eclipse.lsp4j.services.LanguageClient
import org.eclipse.lsp4j.services.LanguageClientAware
import org.eclipse.lsp4j.services.LanguageServer
import org.eclipse.lsp4j.services.TextDocumentService
import org.eclipse.lsp4j.services.WorkspaceService
import java.util.concurrent.CompletableFuture
import kotlin.system.exitProcess

/**
 * Language server for tests, run in a process of its own. Before it publishes the (empty)
 * diagnostics of a document that is opened, it writes more to its standard error output than an
 * operating system's pipe holds, as a server that logs to standard error output does over
 * several documents. If the client neither reads nor redirects that output, the server blocks
 * and never publishes the diagnostics.
 */
@Suppress("TooManyFunctions")
class StderrFloodingLanguageServer :
  LanguageServer,
  LanguageClientAware,
  TextDocumentService,
  WorkspaceService {
  private var client: LanguageClient? = null

  override fun connect(client: LanguageClient?) {
    this.client = client
  }

  override fun initialize(params: InitializeParams?): CompletableFuture<InitializeResult> =
    CompletableFuture.completedFuture(InitializeResult(ServerCapabilities()))

  override fun shutdown(): CompletableFuture<Any> = CompletableFuture.completedFuture(null)

  override fun exit() {
    exitProcess(0)
  }

  override fun getTextDocumentService(): TextDocumentService = this

  override fun getWorkspaceService(): WorkspaceService = this

  override fun didOpen(params: DidOpenTextDocumentParams?) {
    val uri: String = params?.textDocument?.uri ?: return
    val line: String = "x".repeat(LINE_LENGTH - 1) + "\n"

    repeat(STANDARD_ERROR_OUTPUT_SIZE / LINE_LENGTH) { System.err.print(line) }
    System.err.flush()

    this.client?.publishDiagnostics(PublishDiagnosticsParams(uri, emptyList()))
  }

  override fun didChange(params: DidChangeTextDocumentParams?) {
  }

  override fun didClose(params: DidCloseTextDocumentParams?) {
  }

  override fun didSave(params: DidSaveTextDocumentParams?) {
  }

  override fun didChangeConfiguration(params: DidChangeConfigurationParams?) {
  }

  override fun didChangeWatchedFiles(params: DidChangeWatchedFilesParams?) {
  }

  companion object {
    private const val LINE_LENGTH = 1024

    // 1 MiB, far more than a pipe holds on Windows, Linux, or macOS
    private const val STANDARD_ERROR_OUTPUT_SIZE = 1024 * 1024

    @JvmStatic
    fun main(arguments: Array<String>) {
      val server = StderrFloodingLanguageServer()
      val launcher = LSPLauncher.createServerLauncher(server, System.`in`, System.out)
      server.connect(launcher.remoteProxy)
      launcher.startListening().get()
    }

    /**
     * Command line that starts this server with the Java runtime and the class path of the
     * tests.
     */
    fun getCommandLine(): List<String> =
      listOf(
        ProcessHandle
          .current()
          .info()
          .command()
          .orElseThrow(),
        "-classpath",
        System.getProperty("java.class.path"),
        StderrFloodingLanguageServer::class.java.name,
      )
  }
}
