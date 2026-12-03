/* Copyright (C) 2021-2025
 * Julian Valentin, Daniel Spitzer, lsp-cli-plus Development Community
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package org.bsplines.lspcli.client

import org.bsplines.lspcli.tools.I18n

/** Thrown instead of waiting for a language server whose process has ended. */
class LanguageServerExitedException(
  val exitCode: Int,
) : RuntimeException(I18n.format("serverExitedWithExitCode", exitCode.toString()))
