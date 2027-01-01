package space.manus.kinodom

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : Activity() {
    private enum class Section { FTP, TV, CAM }

    private sealed class Row {
        data class Head(val text: String) : Row()
        data class Item(val title: String, val sub: String, val click: () -> Unit) : Row()
    }

    private data class Channel(val name: String, val url: String, val group: String)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    private lateinit var status: TextView
    private lateinit var list: RecyclerView
    private val adapter = RowsAdapter()
    private val navButtons = mutableListOf<TextView>()

    private var section = Section.FTP
    private var server: FtpServer? = null
    private var ftpPath = "/"
    private val ftpBack = ArrayDeque<String>()
    private var channels = listOf<Channel>()
    private var tvLimit = 100
    private var tvKey = "ru"

    private val playlists = listOf(
        "ru" to "https://iptv-org.github.io/iptv/countries/ru.m3u",
        "movies" to "https://iptv-org.github.io/iptv/categories/movies.m3u",
        "pl" to "https://iptv-org.github.io/iptv/countries/pl.m3u",
        "ua" to "https://iptv-org.github.io/iptv/countries/ua.m3u",
        "md" to "https://iptv-org.github.io/iptv/countries/md.m3u",
        "by" to "https://iptv-org.github.io/iptv/countries/by.m3u",
        "news" to "https://iptv-org.github.io/iptv/categories/news.m3u",
        "kids" to "https://iptv-org.github.io/iptv/categories/kids.m3u"
    )

    private val cameras = listOf(
        "Brama Portowa" to "https://lantech.com.pl/_lantech/kamery_nowex6.php?cam=bramaportowa",
        "Wały Chrobrego" to "https://lantech.com.pl/_lantech/kamery_nowe.php?cam=zuw",
        "Wały Chrobrego 2" to "https://lantech.com.pl/_lantech/kamery_nowe.php?cam=walyzmariny",
        "Panorama" to "https://lantech.com.pl/live-szczecin-szczecin-panorama/",
        "Река Одра" to "https://lantech.com.pl/widok-na-rzeke-odre-6-kamer/",
        "Łasztownia" to "https://lantech.com.pl/_lantech/kamery_nowe.php?cam=lasztownia",
        "Lastadia" to "https://lantech.com.pl/_lantech/kamery_nowe.php?cam=lastadiabulwary",
        "Most Długi" to "https://lantech.com.pl/_lantech/kamery_nowe.php?cam=katedra2",
        "Plac Rodła" to "https://lantech.com.pl/_lantech/kamery_nowe.php?cam=pazim1",
        "Wyzwolenia" to "https://lantech.com.pl/_lantech/kamery_nowe.php?cam=pazim2",
        "Базилика" to "https://lantech.com.pl/_lantech/kamery_nowe.php?cam=katedra1",
        "Wieża Bismarcka" to "https://lantech.com.pl/_lantech/kamery_nowe.php?cam=wiezabismarka",
        "Świnoujście пляж" to "https://lantech.com.pl/kamera-na-zywo-swinoujscie-port-plaza/",
        "Świnoujście порт" to "https://lantech.com.pl/kamera-na-zywo-swinoujscie-port/",
        "Międzyzdroje" to "https://lantech.com.pl/live-szczecin/kamery-na-zywo-miedzyzdroje-panorama/",
        "Dziwnów" to "https://lantech.com.pl/kamery-na-zywo-dziwnow-plaza/"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#080b12"))
        }
        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0b0f18"))
            setPadding(dp(12), dp(18), dp(12), dp(18))
        }
        val brand = TextView(this).apply {
            text = "КиноДом"
            setTextColor(Color.WHITE)
            textSize = 22f
            setPadding(dp(8), dp(4), dp(8), dp(18))
        }
        nav.addView(brand)
        listOf(
            "Кинотека" to Section.FTP,
            "Телевидение" to Section.TV,
            "Камеры" to Section.CAM
        ).forEach { (label, sec) ->
            val b = navButton(label)
            b.setOnClickListener { openSection(sec) }
            navButtons += b
            nav.addView(b, LinearLayout.LayoutParams(dp(210), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            })
        }
        root.addView(nav, LinearLayout.LayoutParams(dp(240), ViewGroup.LayoutParams.MATCH_PARENT))

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        status = TextView(this).apply {
            setTextColor(Color.parseColor("#9ba8bb"))
            textSize = 16f
            setPadding(dp(8), dp(6), dp(8), dp(10))
        }
        content.addView(status)
        list = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = this@MainActivity.adapter
            isFocusable = false
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        }
        content.addView(list, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        root.addView(content, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        setContentView(root)
        openSection(Section.FTP)
        navButtons.first().requestFocus()
    }

    private fun openSection(sec: Section) {
        section = sec
        server = null
        ftpPath = "/"
        ftpBack.clear()
        navButtons.forEachIndexed { i, b ->
            val on = i == when (sec) {
                Section.FTP -> 0
                Section.TV -> 1
                Section.CAM -> 2
            }
            b.setTextColor(if (on) Color.WHITE else Color.parseColor("#9ba8bb"))
        }
        when (sec) {
            Section.FTP -> showServers()
            Section.TV -> showTv()
            Section.CAM -> showCams()
        }
    }

    private fun showServers() {
        status.text = "FTP-серверы. Выберите пультом и нажмите OK."
        adapter.submit(FtpCatalog.servers.map { s ->
            Row.Item(s.name, "${s.host}:${s.port}", {
                server = s
                ftpPath = "/"
                ftpBack.clear()
                openDir()
            })
        })
    }

    private fun openDir() {
        val current = server ?: return
        val path = ftpPath
        runIo("FTP ${current.name} · $path") {
            val entries = FtpCatalog.list(current, path)
            val rows = mutableListOf<Row>()
            if (path != "/") {
                rows += Row.Item("Наверх", FtpCatalog.parent(path), { goUp() })
            }
            if (entries.isEmpty()) {
                rows += Row.Head("Пусто или сервер не отдал список видео")
            }
            entries.forEach { e ->
                val sub = if (e.dir) "Папка" else formatSize(e.size)
                rows += Row.Item(if (e.dir) "📁 ${e.name}" else e.name, sub, {
                    if (e.dir) {
                        ftpBack.addLast(ftpPath)
                        ftpPath = if (e.path.endsWith("/")) e.path else e.path + "/"
                        openDir()
                    } else {
                        play(e.name, FtpCatalog.playUri(current, e.path))
                    }
                })
            }
            rows
        }
    }

    private fun goUp() {
        ftpPath = if (ftpBack.isEmpty()) "/" else ftpBack.removeLast()
        openDir()
    }

    private fun showTv() {
        val filters = playlists.map { (key, _) ->
            val label = when (key) {
                "ru" -> "Россия"
                "movies" -> "Кино"
                "pl" -> "Польша"
                "ua" -> "Украина"
                "md" -> "Молдова"
                "by" -> "Беларусь"
                "news" -> "Новости"
                "kids" -> "Детские"
                else -> key
            }
            Row.Item(label, if (key == tvKey) "выбрано" else "плейлист", {
                tvKey = key
                channels = emptyList()
                tvLimit = 100
                showTv()
            })
        }
        if (channels.isEmpty()) {
            val url = playlists.first { it.first == tvKey }.second
            runIo("Загружаю каналы…") {
                channels = loadM3u(url)
                buildTvRows(filters)
            }
        } else {
            status.text = "Каналов: ${channels.size}. OK — смотреть. Влево/вправо в плеере — перемотка."
            adapter.submit(buildTvRows(filters))
        }
    }

    private fun buildTvRows(filters: List<Row.Item>): List<Row> {
        val rows = mutableListOf<Row>()
        rows += Row.Head("Подборки")
        rows += filters
        rows += Row.Head("Каналы")
        channels.take(tvLimit).forEach { c ->
            rows += Row.Item(c.name, c.group.ifBlank { "ТВ" }, { play(c.name, c.url) })
        }
        if (channels.size > tvLimit) {
            rows += Row.Item("Показать ещё", "${channels.size - tvLimit} скрыто", {
                tvLimit += 100
                showTv()
            })
        }
        return rows
    }

    private fun showCams() {
        status.text = "Камеры Щецина. Страница откроется, поток перехватится в плеер."
        adapter.submit(cameras.map { (name, url) ->
            Row.Item(name, "Щецин", {
                startActivity(Intent(this, WebActivity::class.java).apply {
                    putExtra("url", url)
                    putExtra("title", name)
                })
            })
        })
    }

    private fun play(title: String, url: String) {
        startActivity(Intent(this, PlayerActivity::class.java).apply {
            putExtra("title", title)
            putExtra("url", url)
        })
    }

    private fun runIo(label: String, block: suspend () -> List<Row>) {
        job?.cancel()
        status.text = label
        job = scope.launch {
            try {
                val rows = withContext(Dispatchers.IO) { block() }
                if (!isActive()) return@launch
                adapter.submit(rows)
                status.text = "$label · ${rows.count { it is Row.Item }}"
                list.post {
                    list.findViewHolderForAdapterPosition(0)?.itemView?.requestFocus()
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) return@launch
                status.text = e.message ?: "Ошибка"
                adapter.submit(listOf(Row.Head(e.message ?: "Ошибка")))
            }
        }
    }

    private fun isActive() = job?.isActive == true

    private fun loadM3u(url: String): List<Channel> {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 20000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "KinodomTV/2.0")
        }
        conn.inputStream.use { input ->
            val reader = BufferedReader(InputStreamReader(input, Charsets.UTF_8))
            val out = ArrayList<Channel>(256)
            var name = ""
            var group = ""
            reader.forEachLine { raw ->
                val line = raw.trim()
                if (line.startsWith("#EXTINF")) {
                    name = line.substringAfter(",", "").trim()
                    group = Regex("""group-title=\"([^\"]*)\"""").find(line)?.groupValues?.get(1).orEmpty()
                } else if (line.isNotEmpty() && !line.startsWith("#") && name.isNotEmpty()) {
                    if (line.startsWith("http")) out += Channel(name, line, group)
                    name = ""
                    group = ""
                }
            }
            return out.distinctBy { it.url }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_ESCAPE) {
            if (section == Section.FTP && server != null) {
                if (ftpPath != "/" && (ftpBack.isNotEmpty() || ftpPath.length > 1)) goUp()
                else {
                    server = null
                    showServers()
                }
                return true
            }
            if (section != Section.FTP) {
                openSection(Section.FTP)
                navButtons.first().requestFocus()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun navButton(text: String) = TextView(this).apply {
        this.text = text
        textSize = 18f
        setTextColor(Color.parseColor("#9ba8bb"))
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(16), dp(14), dp(16), dp(14))
        isFocusable = true
        isClickable = true
        background = focusDrawable("#1a2744", "#243b66")
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun focusDrawable(normal: String, focused: String): StateListDrawable {
        fun shape(color: String, stroke: Boolean) = GradientDrawable().apply {
            setColor(Color.parseColor(color))
            cornerRadius = dp(14).toFloat()
            if (stroke) setStroke(dp(3), Color.parseColor("#8cb1ff"))
        }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), shape(focused, true))
            addState(intArrayOf(), shape(normal, false))
        }
    }

    private fun formatSize(size: Long): String {
        if (size <= 0) return "файл"
        val mb = size / (1024.0 * 1024.0)
        return if (mb >= 1024) String.format("%.1f ГБ", mb / 1024) else String.format("%.0f МБ", mb)
    }

    private inner class RowsAdapter : RecyclerView.Adapter<RowsAdapter.Holder>() {
        private var rows: List<Row> = emptyList()

        fun submit(next: List<Row>) {
            rows = next
            notifyDataSetChanged()
        }

        override fun getItemViewType(position: Int) = if (rows[position] is Row.Head) 0 else 1

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val tv = TextView(this@MainActivity)
            if (viewType == 0) {
                tv.setTextColor(Color.parseColor("#9ba8bb"))
                tv.textSize = 14f
                tv.setPadding(dp(8), dp(14), dp(8), dp(6))
                tv.isFocusable = false
            } else {
                tv.setTextColor(Color.WHITE)
                tv.textSize = 18f
                tv.setPadding(dp(16), dp(14), dp(16), dp(14))
                tv.isFocusable = true
                tv.isClickable = true
                tv.background = focusDrawable("#111722", "#243b66")
            }
            tv.layoutParams = RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) }
            return Holder(tv)
        }

        override fun getItemCount() = rows.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val row = rows[position]
            val tv = holder.view
            when (row) {
                is Row.Head -> tv.text = row.text
                is Row.Item -> {
                    tv.text = if (row.sub.isBlank()) row.title else "${row.title}\n${row.sub}"
                    tv.setOnClickListener { row.click() }
                }
            }
        }

        inner class Holder(val view: TextView) : RecyclerView.ViewHolder(view)
    }
}
