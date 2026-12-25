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
import org.eclipse.lsp4j.MessageParams
import org.eclipse.lsp4j.MessageType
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
 * Language server for tests, run in a process of its own. For each document that is opened, it
 * sends a `window/showMessage` of the type given on its command line, then publishes as many
 * diagnostics as given there.
 */
@Suppress("TooManyFunctions")
class MessageLanguageServer(
  private val messageType: MessageType,
  private val numberOfDiagnostics: Int,
) : LanguageServer,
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
    val diagnostics: List<Diagnostic> =
      List(this.numberOfDiagnostics) {
        Diagnostic(Range(Position(0, 0), Position(0, 1)), "Test diagnostic")
      }
    this.client?.showMessage(MessageParams(this.messageType, MESSAGE))
    this.client?.publishDiagnostics(PublishDiagnosticsParams(uri, diagnostics))
  }

  override fun codeAction(
    params: CodeActionParams?,
  ): CompletableFuture<List<Either<Command, CodeAction>>> =
    CompletableFuture.completedFuture(emptyList())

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
    const val MESSAGE = "Test message"

    @JvmStatic
    fun main(arguments: Array<String>) {
      val server = MessageLanguageServer(MessageType.valueOf(arguments[0]), arguments[1].toInt())
      val launcher = LSPLauncher.createServerLauncher(server, System.`in`, System.out)
      server.connect(launcher.remoteProxy)
      launcher.startListening().get()
    }

    /**
     * Command line that starts this server with the Java runtime and the class path of the
     * tests.
     */
    fun getCommandLine(
      messageType: MessageType,
      numberOfDiagnostics: Int,
    ): List<String> =
      listOf(
        ProcessHandle
          .current()
          .info()
          .command()
          .orElseThrow(),
        "-classpath",
        System.getProperty("java.class.path"),
        MessageLanguageServer::class.java.name,
        messageType.name,
        numberOfDiagnostics.toString(),
      )
  }
}
