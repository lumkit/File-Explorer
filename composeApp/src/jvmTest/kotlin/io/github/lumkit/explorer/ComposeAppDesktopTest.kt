package io.github.lumkit.explorer

import io.github.lumkit.explorer.data.ExplorerFileRepository
import io.github.lumkit.explorer.mvi.PreviewKind
import io.github.lumkit.explorer.mvi.SortMode
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ComposeAppDesktopTest {
    private val repository = ExplorerFileRepository()

    @Test
    fun `directories are listed before files and follow name order`() {
        val root = createTempDirectory().toFile()
        File(root, "beta").mkdirs()
        File(root, "alpha").mkdirs()
        File(root, "zeta.txt").writeText("z")
        File(root, "delta.txt").writeText("d")

        val entries = repository.listEntries(
            directory = root,
            showHidden = true,
            sortMode = SortMode.NameAsc,
        )

        assertEquals(
            listOf("alpha", "beta", "delta.txt", "zeta.txt"),
            entries.map { it.name },
        )
    }

    @Test
    fun `image file can be detected for preview`() {
        val root = createTempDirectory().toFile()
        val image = File(root, "cover.png").apply {
            writeText("not a real image but valid extension")
        }

        val entries = repository.listEntries(
            directory = root,
            showHidden = true,
            sortMode = SortMode.NameAsc,
        )

        assertTrue(entries.single { it.path == image.absolutePath }.canPreviewImage)
    }

    @Test
    fun `svg file can be detected as svg preview`() {
        val root = createTempDirectory().toFile()
        val image = File(root, "icon.svg").apply {
            writeText("""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 16 16"></svg>""")
        }

        val entry = repository.listEntries(
            directory = root,
            showHidden = true,
            sortMode = SortMode.NameAsc,
        ).single { it.path == image.absolutePath }

        assertTrue(entry.canPreviewImage)
        assertEquals(PreviewKind.Svg, entry.previewKind)
    }
}
