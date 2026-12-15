package echo.music.echoui.cli

import kotlin.system.exitProcess

fun main(args: Array<String>) {
  System.setProperty("java.awt.headless", "true")
  exitProcess(Cli(System.out, System.err).run(args.toList()))
}
