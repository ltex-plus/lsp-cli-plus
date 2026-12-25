/* Copyright (C) 2021-2025
 * Julian Valentin, Daniel Spitzer, lsp-cli-plus Development Community
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package org.bsplines.lspcli.client

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.bsplines.lspcli.server.LspCliLanguageServer
import org.bsplines.lspcli.tools.FileIo
import org.bsplines.lspcli.tools.I18n
import org.bsplines.lspcli.tools.Logging
import org.eclipse.lsp4j.ClientCapabilities
import org.eclipse.lsp4j.ConfigurationItem
import org.eclipse.lsp4j.ConfigurationParams
import org.eclipse.lsp4j.Diagnostic
import org.eclipse.lsp4j.InitializeParams
import org.eclipse.lsp4j.MessageActionItem
import org.eclipse.lsp4j.MessageParams
import org.eclipse.lsp4j.MessageType
import org.eclipse.lsp4j.PublishDiagnosticsParams
import org.eclipse.lsp4j.ShowMessageRequestParams
import org.eclipse.lsp4j.WorkspaceClientCapabilities
import org.eclipse.lsp4j.WorkspaceFolder
import org.eclipse.lsp4j.jsonrpc.Launcher
import org.eclipse.lsp4j.jsonrpc.services.ServiceEndpoints
import org.eclipse.lsp4j.launch.LSPLauncher
import org.eclipse.lsp4j.services.LanguageClient
import org.eclipse.lsp4j.services.LanguageServer
import java.nio.file.Path
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.logging.Level

class LspCliLanguageClient(
  serverCommandLine: List<String>,
  serverWorkingDirPath: Path? = null,
  clientConfigurationFilePath: Path? = null,
  workspaceFolderPath: Path? = null,
  initializationOptionsFilePath: Path? = null,
) : LanguageClient {
  private val initializeParams: InitializeParams =
    createInitializeParams(
      workspaceFolderPath ?: Path.of(""),
      initializationOptionsFilePath?.let {
        JsonParser.parseString(FileIo.readFileWithException(it))
      },
    )
  val languageServerProcess: Process =
    startLanguageServerProcess(serverCommandLine, serverWorkingDirPath)
  val languageServer: LanguageServer = initializeLanguageServer()
  val clientConfiguration: JsonObject =
    if (clientConfigurationFilePath != null) {
      JsonParser.parseString(FileIo.readFileWithException(clientConfigurationFilePath)).asJsonObject
    } else {
      JsonObject()
    }

  private val _diagnosticsMap: MutableMap<String, List<Diagnostic>> = HashMap()
  val diagnosticsMap: Map<String, List<Diagnostic>>
    get() = _diagnosticsMap

  override fun telemetryEvent(params: Any?) {
  }

  override fun publishDiagnostics(params: PublishDiagnosticsParams?) {
    val uri: String = params?.uri ?: return
    val diagnostics: List<Diagnostic> = params.diagnostics ?: return
    this._diagnosticsMap[uri] = diagnostics
  }

  /** Whether the language server has sent a `window/showMessage` of type Error. */
  @Volatile
  var hasReceivedErrorMessage: Boolean = false
    private set

  /**
   * Print an error or a warning to standard error output, so that it does not mix with the
   * diagnostics on standard output. Other messages are only logged, which `--verbose` shows.
   */
  override fun showMessage(params: MessageParams?) {
    val message: String = params?.message ?: return

    when (params.type) {
      MessageType.Error -> {
        this.hasReceivedErrorMessage = true
        System.err.println("error: $message")
      }

      MessageType.Warning -> {
        System.err.println("warning: $message")
      }

      else -> {
        Logging.logger.info(message)
      }
    }
  }

  override fun showMessageRequest(
    params: ShowMessageRequestParams?,
  ): CompletableFuture<MessageActionItem> = CompletableFuture.completedFuture(MessageActionItem())

  override fun logMessage(params: MessageParams?) {
  }

  override fun configuration(
    configurationParams: ConfigurationParams?,
  ): CompletableFuture<List<Any>> {
    if (configurationParams == null) return CompletableFuture.completedFuture(emptyList())
    val result = ArrayList<JsonElement>()

    for (ignored: ConfigurationItem in configurationParams.items) {
      result.add(clientConfiguration)
    }

    return CompletableFuture.completedFuture(result)
  }

  override fun workspaceFolders(): CompletableFuture<List<WorkspaceFolder>> =
    CompletableFuture.completedFuture(this.initializeParams.workspaceFolders)

  companion object {
    /**
     * Create the parameters of the `initialize` request. The workspace folder is sent as
     * `rootUri` and as the only entry of `workspaceFolders`, as an editor sends the folder it
     * opened, and the client declares the `workspace.workspaceFolders` capability that the
     * latter requires. A relative workspace folder is resolved against the current working
     * directory.
     */
    fun createInitializeParams(
      workspaceFolderPath: Path,
      initializationOptions: JsonElement? = null,
    ): InitializeParams {
      val absoluteWorkspaceFolderPath: Path = workspaceFolderPath.toAbsolutePath().normalize()
      val workspaceFolderUri: String = absoluteWorkspaceFolderPath.toUri().toString()
      // A root directory such as C:\ or / has no file name; use the whole path then.
      val workspaceFolderName: String =
        (absoluteWorkspaceFolderPath.fileName ?: absoluteWorkspaceFolderPath).toString()

      val workspaceClientCapabilities = WorkspaceClientCapabilities()
      workspaceClientCapabilities.workspaceFolders = true
      val clientCapabilities = ClientCapabilities()
      clientCapabilities.workspace = workspaceClientCapabilities

      val initializeParams = InitializeParams()
      initializeParams.capabilities = clientCapabilities
      initializeParams.rootUri = workspaceFolderUri
      initializeParams.workspaceFolders =
        listOf(WorkspaceFolder(workspaceFolderUri, workspaceFolderName))
      initializeParams.initializationOptions = initializationOptions
      return initializeParams
    }

    private fun startLanguageServerProcess(
      serverCommandLine: List<String>,
      serverWorkingDirPath: Path? = null,
    ): Process {
      val absoluteServerCommandLine: MutableList<String> = serverCommandLine.toMutableList()

      if (serverWorkingDirPath != null) {
        absoluteServerCommandLine[0] =
          serverWorkingDirPath.resolve(absoluteServerCommandLine[0]).toString()
      }

      Logging.logger.info(
        I18n.format(
          "startingLanguageServer",
          absoluteServerCommandLine.joinToString(" "),
          serverWorkingDirPath?.toFile(),
        ),
      )

      // Language servers write their log to standard error output, which nothing here reads. Left
      // a pipe, it fills up, and the server blocks in its next write to it, so that diagnostics
      // are never published (ltex-plus/ltex-ls-plus#231). Pass it through with --verbose, which
      // sets the log level to INFO, and discard it otherwise.
      val serverLogRedirect: ProcessBuilder.Redirect =
        if (Logging.logger.isLoggable(Level.INFO)) {
          ProcessBuilder.Redirect.INHERIT
        } else {
          ProcessBuilder.Redirect.DISCARD
        }
      val processBuilder: ProcessBuilder =
        ProcessBuilder(absoluteServerCommandLine)
          .directory(serverWorkingDirPath?.toFile())
          .redirectError(serverLogRedirect)
      val process: Process = processBuilder.start()
      Runtime.getRuntime().addShutdownHook(Thread(process::destroy))

      return process
    }
  }

  private fun initializeLanguageServer(): LanguageServer {
    val executorService: ExecutorService = Executors.newSingleThreadScheduledExecutor()

    val launcherBuilder = LSPLauncher.Builder<LspCliLanguageServer>()
    launcherBuilder.setLocalService(this)
    launcherBuilder.setRemoteInterface(LspCliLanguageServer::class.javaObjectType)
    launcherBuilder.setInput(this.languageServerProcess.inputStream)
    launcherBuilder.setOutput(this.languageServerProcess.outputStream)
    launcherBuilder.setExecutorService(executorService)

    val launcher: Launcher<LspCliLanguageServer> = launcherBuilder.create()
    // Fail requests once the server's process ends instead of waiting for them forever.
    val server: LanguageServer =
      ServiceEndpoints.toServiceObject(
        LanguageServerProcessEndpoint(launcher.remoteEndpoint, this.languageServerProcess),
        LspCliLanguageServer::class.java,
      )
    launcher.startListening()
    executorService.shutdown()

    Logging.logger.info(
      I18n.format("initializingLanguageServer", this.initializeParams.rootUri),
    )
    server.initialize(this.initializeParams).get()
    return server
  }
}
