package dev.flashdance.spike.database

import dev.flashdance.data.CollectionFiles
import dev.flashdance.data.DataFolder
import dev.flashdance.data.DataPlatform
import dev.flashdance.data.desktop
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toPath

/**
 * `bench <folder>`: the folder holds a `flashdance.db` made by the sample tool. `KillTest` does the killing.
 */
fun main(args: Array<String>) =
    runBlocking {
        check(args.size == 2 && args[0] == "bench") { "bench <folder>" }
        bench(
            CollectionFiles(DataPlatform.desktop(), DataFolder(args[1].toPath(normalize = true))),
            ::println,
        )
    }
