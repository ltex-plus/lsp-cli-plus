/* Copyright (C) 2021-2025
 * Julian Valentin, Daniel Spitzer, lsp-cli-plus Development Community
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package org.bsplines.lspcli.client

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.eclipse.lsp4j.InitializeParams
import org.eclipse.lsp4j.jsonrpc.json.MessageJsonHandler
import org.eclipse.lsp4j.jsonrpc.services.ServiceEndpoints
import org.eclipse.lsp4j.services.LanguageServer
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LspCliLanguageClientTest {
  @TempDir
  lateinit var tempDirPath: Path

  @Test
  fun testCreateInitializeParamsSendsWorkspaceFolder() {
    val workspaceFolderPath: Path = this.tempDirPath.resolve("project")
    workspaceFolderPath.toFile().mkdir()

    val params: InitializeParams =
      LspCliLanguageClient.createInitializeParams(workspaceFolderPath)
    val expectedUri: String = workspaceFolderPath.toUri().toString()

    assertEquals(expectedUri, params.rootUri)
    assertEquals(1, params.workspaceFolders.size)
    assertEquals(expectedUri, params.workspaceFolders[0].uri)
    assertEquals("project", params.workspaceFolders[0].name)
    assertTrue(params.capabilities.workspace.workspaceFolders)
    // The client answers workspace/configuration as before, without declaring it.
    assertNull(params.capabilities.workspace.configuration)
    assertNull(params.initializationOptions)
  }

  @Test
  fun testCreateInitializeParamsResolvesRelativeWorkspaceFolder() {
    val params: InitializeParams = LspCliLanguageClient.createInitializeParams(Path.of(""))
    val currentDirPath: Path = Path.of("").toAbsolutePath()

    assertEquals(currentDirPath.toUri().toString(), params.rootUri)
    assertEquals(currentDirPath.fileName.toString(), params.workspaceFolders[0].name)

    val normalizedParams: InitializeParams =
      LspCliLanguageClient.createInitializeParams(this.tempDirPath.resolve("project/.."))
    assertEquals(this.tempDirPath.toUri().toString(), normalizedParams.rootUri)
  }

  @Test
  fun testCreateInitializeParamsSerializesInitializationOptions() {
    val initializationOptions: JsonObject =
      JsonParser
        .parseString("""{"ltex": {"externalFiles": {"managedByEditor": false}}}""")
        .asJsonObject
    val params: InitializeParams =
      LspCliLanguageClient.createInitializeParams(this.tempDirPath, initializationOptions)

    // Serialize the parameters as LSP4J sends them to the language server.
    val jsonHandler =
      MessageJsonHandler(ServiceEndpoints.getSupportedMethods(LanguageServer::class.java))
    val json: JsonObject =
      JsonParser.parseString(jsonHandler.gson.toJson(params)).asJsonObject

    assertEquals(initializationOptions, json.get("initializationOptions"))
    assertEquals(this.tempDirPath.toUri().toString(), json.get("rootUri").asString)
    assertEquals(1, json.getAsJsonArray("workspaceFolders").size())
    assertFalse(json.has("rootPath"))
    assertTrue(
      json
        .getAsJsonObject("capabilities")
        .getAsJsonObject("workspace")
        .get("workspaceFolders")
        .asBoolean,
    )
  }
}
