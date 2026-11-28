package com.docker.setudockpk.service;

import lombok.extern.slf4j.Slf4j;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Fast path for starting the Docker engine, launched from {@code main()} so it runs in parallel
 * with the JVM/Spring startup (the engine doesn't need Spring at all).
 *
 * <p>It runs a single shell script in one {@code wsl.exe} call. The full start in
 * {@link WSLDistroSetupService#startDockerServices()} makes ~25 separate wsl.exe calls (0.3-1s
 * each) plus DNS/iptables checks, which is right for first-time setup and repairs but slow for
 * an everyday start. If this fast path fails (non-zero exit), the full start runs as before.
 */
@Slf4j
public final class EngineBootstrap {

    private static final String DISTRO = "SetuDockPK";
    private static volatile CompletableFuture<Integer> result = CompletableFuture.completedFuture(-1);

    private EngineBootstrap() {}

    /** Exit codes of the script: 0 = engine launched (or already running). */
    private static final String SCRIPT = """
        export PATH=/usr/local/bin:/usr/bin:/bin:/usr/sbin:/sbin
        umask 022
        if pidof dockerd >/dev/null && pidof containerd >/dev/null; then exit 0; fi
        command -v daemonize >/dev/null || exit 4
        [ -x /usr/local/bin/containerd ] && [ -x /usr/local/bin/dockerd ] || exit 3
        [ -f /etc/containerd/config.toml ] || exit 3
        for p in $(pidof dockerd) $(pidof containerd); do kill $p 2>/dev/null; done
        i=0; while pidof containerd >/dev/null && [ $i -lt 10 ]; do sleep 1; i=$((i+1)); done
        for p in $(pidof dockerd) $(pidof containerd); do kill -9 $p 2>/dev/null; done
        mkdir -p /run/containerd /var/lib/containerd /var/log /var/run
        rm -f /run/containerd/containerd.sock /run/containerd.pid /run/dockerd.pid /var/run/docker.sock
        daemonize /usr/bin/env sh -c '/usr/local/bin/containerd --config /etc/containerd/config.toml >> /var/log/containerd.log 2>&1'
        i=0; while [ ! -S /run/containerd/containerd.sock ] && [ $i -lt 60 ]; do sleep 1; i=$((i+1)); done
        [ -S /run/containerd/containerd.sock ] || exit 5
        p=$(pidof containerd) && echo ${p%% *} > /run/containerd.pid
        daemonize /usr/bin/env sh -c '/usr/local/bin/dockerd --host unix:///var/run/docker.sock --host tcp://127.0.0.1:2375 --tls=false --pidfile /run/dockerd.pid --containerd /run/containerd/containerd.sock >> /var/log/dockerd.log 2>&1'
        exit 0
        """;

    /** Starts the fast path in the background. Safe to call when the distro doesn't exist. */
    public static void startAsync() {
        result = CompletableFuture.supplyAsync(() -> {
            long t0 = System.nanoTime();
            try {
                // Non-login shell on purpose: from a login shell (-l) dockerd dies when it exits
                Process p = new ProcessBuilder("wsl", "-d", DISTRO, "-u", "root", "--cd", "/",
                        "--exec", "/bin/sh", "-c", SCRIPT)
                    .redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .start();
                if (!p.waitFor(120, TimeUnit.SECONDS)) {
                    p.destroyForcibly();
                    return -2;
                }
                int code = p.exitValue();
                log.info(" Engine fast start finished with code {} in {} ms", code,
                    (System.nanoTime() - t0) / 1_000_000);
                return code;
            } catch (Exception e) {
                log.info(" Engine fast start not possible: {}", e.getMessage());
                return -1;
            }
        });
    }

    /**
     * Waits for the fast path (if one is running) so the full start doesn't race it.
     * @return true if it launched the engine (dockerd may still be initialising)
     */
    public static boolean awaitLaunched(long timeoutSeconds) {
        try {
            return result.get(timeoutSeconds, TimeUnit.SECONDS) == 0;
        } catch (Exception e) {
            return false;
        }
    }
}
