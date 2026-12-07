// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.root;

interface IShizukuShellService {
    String runCommand(String command, long timeoutMs);
    void destroy();
}
