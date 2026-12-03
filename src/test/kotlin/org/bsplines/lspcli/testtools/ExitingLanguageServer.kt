/* Copyright (C) 2021-2025
 * Julian Valentin, Daniel Spitzer, lsp-cli-plus Development Community
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package org.bsplines.lspcli.testtools

import org.eclipse.lsp4j.CodeAction
import org.eclipse.lsp4j.CodeActionParams
import org.eclipse.lsp4j.Command
import org.eclipse.lsp4j.Diagnostic
import org.eclipse.lsp4j.DidChangeConfigurationParams
import org.eclipse.lsp4j.DidChangeTextDocumentParams
import org.eclipse.lsp4j.DidChangeWatchedFilesParams
import org.eclipse.lsp4j.DidCloseTextDocumentParams
import org.eclipse.lsp4j.DidOpenTextDocumentParams
import org.eclipse.lsp4j.DidSaveTextDocumentParams
import org.eclipse.lsp4j.InitializeParams
import org.eclipse.lsp4j.InitializeResult
import org.eclipse.lsp4j.Position
import org.eclipse.lsp4j.PublishDiagnosticsParams
import org.eclipse.lsp4j.Range
import org.eclipse.lsp4j.ServerCapabilities
import org.eclipse.lsp4j.jsonrpc.messages.Either
import org.eclipse.lsp4j.launch.LSPLauncher
import org.eclipse.lsp4j.services.LanguageClient
import org.eclipse.lsp4j.services.LanguageClientAware
import org.eclipse.lsp4j.services.LanguageServer
import org.eclipse.lsp4j.services.TextDocumentService
import org.eclipse.lsp4j.services.WorkspaceService
import java.util.concurrent.CompletableFuture
import kotlin.system.exitProcess

/**
 * Language server for tests, run in a process of its own, that exits with [EXIT_CODE] at
 * [exitPoint], as a server that crashes does. Up to then, it answers requests and publishes one
 * diagnostic for each document that is opened.
 */
@Suppress("TooManyFunctions")
class ExitingLanguageServer(
  private val exitPoint: ExitPoint,
) : LanguageServer,
  LanguageClientAware,
  TextDocumentService,
  WorkspaceService {
  enum class ExitPoint {
    /** On start, before the server reads the `initialize` request */
    Start,

    /** When a document is opened, before the server publishes the document's diagnostics */
    DidOpen,

    /** When code actions are requested, after the server has published the diagnostics */
    CodeAction,
  }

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
    if (this.exitPoint == ExitPoint.DidOpen) exitProcess(EXIT_CODE)
    val uri: String = params?.textDocument?.uri ?: return
    val diagnostic = Diagnostic(Range(Position(0, 0), Position(0, 1)), "Test diagnostic")
    this.client?.publishDiagnostics(PublishDiagnosticsParams(uri, listOf(diagnostic)))
  }

  override fun codeAction(
    params: CodeActionParams?,
  ): CompletableFuture<List<Either<Command, CodeAction>>> {
    if (this.exitPoint == ExitPoint.CodeAction) exitProcess(EXIT_CODE)
    return CompletableFuture.completedFuture(emptyList())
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
    const val EXIT_CODE = 42

    @JvmStatic
    fun main(arguments: Array<String>) {
      val exitPoint: ExitPoint = ExitPoint.valueOf(arguments[0])
      if (exitPoint == ExitPoint.Start) exitProcess(EXIT_CODE)

      val server = ExitingLanguageServer(exitPoint)
      val launcher = LSPLauncher.createServerLauncher(server, System.`in`, System.out)
      server.connect(launcher.remoteProxy)
      launcher.startListening().get()
    }

    /**
     * Command line that starts this server with the Java runtime and the class path of the
     * tests.
     */
    fun getCommandLine(exitPoint: ExitPoint): List<String> =
      listOf(
        ProcessHandle
          .current()
          .info()
          .command()
          .orElseThrow(),
        "-classpath",
        System.getProperty("java.class.path"),
        ExitingLanguageServer::class.java.name,
        exitPoint.name,
      )
  }
}
