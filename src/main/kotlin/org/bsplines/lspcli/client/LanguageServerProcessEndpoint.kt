/* Copyright (C) 2021-2025
 * Julian Valentin, Daniel Spitzer, lsp-cli-plus Development Community
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package org.bsplines.lspcli.client

import org.eclipse.lsp4j.jsonrpc.Endpoint
import java.util.concurrent.CompletableFuture

/**
 * Endpoint that sends requests and notifications to a language server through [remoteEndpoint],
 * and fails a request with [LanguageServerExitedException] if the server's [process] ends before
 * the request is answered. LSP4J leaves such a request pending, so that waiting for its result
 * would never end.
 */
class LanguageServerProcessEndpoint(
  private val remoteEndpoint: Endpoint,
  process: Process,
) : Endpoint {
  private val processExit: CompletableFuture<Any?> =
    process.onExit().thenApply { throw LanguageServerExitedException(it.exitValue()) }

  override fun request(
    method: String,
    parameter: Any?,
  ): CompletableFuture<*> {
    @Suppress("UNCHECKED_CAST")
    val result = this.remoteEndpoint.request(method, parameter) as CompletableFuture<Any?>
    return result.applyToEither(this.processExit) { it }
  }

  override fun notify(
    method: String,
    parameter: Any?,
  ) {
    this.remoteEndpoint.notify(method, parameter)
  }
}
