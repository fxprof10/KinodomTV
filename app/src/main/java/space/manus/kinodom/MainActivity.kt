package space.manus.kinodom

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.KeyEvent
import android.view.ViewGroup
import android.widget.EditText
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
    private enum class Section { HOME, MOVIES, TV, CAM, FAV }

    private sealed class Row {
        data class Head(val text: String) : Row()
        data class Item(val title: String, val sub: String, val click: () -> Unit, val long: (() -> Unit)? = null) : Row()
    }

    private data class Channel(val name: String, val url: String, val group: String)

    private val ruPlaylist = "https://iptv-org.github.io/iptv/countries/ru.m3u"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null

    private lateinit var status: TextView
    private lateinit var search: EditText
    private lateinit var list: RecyclerView
    private val adapter = RowsAdapter()
    private val navButtons = mutableListOf<TextView>()

    private var section = Section.HOME
    private var channels = listOf<Channel>()
    private var tvLimit = 80
    private var query = ""

    private val sites = listOf(
        "FMHY — все сайты" to "https://fmhy.net/video#download-sites",
        "VegaMovies" to "https://vegamovies.com/",
        "4KHDHub" to "https://4khdhub.com/",
        "HDHub4u" to "https://hdhub4u.fr/",
        "Cinetaro" to "https://cinetaro.mov/",
        "KatMovieHD" to "https://new.katmoviehd.top/",
        "OlaMovies" to "https://olamovies.dad/",
        "Pahe" to "https://pahe.ink/",
        "ShowBox" to "https://www.showbox.media/",
        "SSR Movies" to "https://ssrmovies.blue/",
        "PSArips" to "https://psarips.is/",
        "FilmGo" to "https://www.filmgo.live/",
        "Free Movies" to "https://free-movies.to/",
        "UHDMovies" to "https://modlist.in/?type=uhdmovies",
        "Levidia" to "https://www.levidia.ch/"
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
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(Color.parseColor("#0b0f18"))
            setPadding(dp(6), dp(12), dp(6), dp(12))
        }
        listOf(
            "\u2302\nГлавная" to Section.HOME,
            "\u25b6\nКинотека" to Section.MOVIES,
            "\u25a3\nТВ" to Section.TV,
            "\u25c9\nКамеры" to Section.CAM,
            "\u2665\nИзбранное" to Section.FAV
        ).forEach { (label, sec) ->
            val b = navButton(label)
            b.setOnClickListener { openSection(sec) }
            navButtons += b
            nav.addView(b, LinearLayout.LayoutParams(dp(92), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(6)
            })
        }
        root.addView(nav, LinearLayout.LayoutParams(dp(104), ViewGroup.LayoutParams.MATCH_PARENT))

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val brand = TextView(this).apply {
            text = "КиноДом"
            setTextColor(Color.WHITE)
            textSize = 22f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(8), 0, dp(12), 0)
        }
        search = EditText(this).apply {
            hint = "Найти канал или сайт…"
            setHintTextColor(Color.parseColor("#6f7d90"))
            setTextColor(Color.WHITE)
            textSize = 16f
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = focusDrawable("#111925", "#243b66")
            isSingleLine = true
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    query = s?.toString().orEmpty().trim()
                    render()
                }
            })
        }
        top.addView(brand)
        top.addView(search, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        content.addView(top)
        status = TextView(this).apply {
            setTextColor(Color.parseColor("#9ba8bb"))
            textSize = 15f
            setPadding(dp(8), dp(8), dp(8), dp(8))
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
        openSection(Section.HOME)
        navButtons.first().requestFocus()
    }

    private fun openSection(sec: Section) {
        section = sec
        navButtons.forEachIndexed { i, b ->
            val on = i == sec.ordinal
            b.setTextColor(if (on) Color.WHITE else Color.parseColor("#9ba8bb"))
        }
        if (sec == Section.TV && channels.isEmpty()) loadTv() else render()
    }

    private fun render() {
        when (section) {
            Section.HOME -> showHome()
            Section.MOVIES -> showMovies()
            Section.TV -> showTv()
            Section.CAM -> showCams()
            Section.FAV -> showFav()
        }
    }

    private fun showHome() {
        status.text = "Кино, телевидение и камеры Щецина"
        adapter.submit(listOf(
            Row.Head("Разделы"),
            Row.Item("Кинотека", "Сайты с фильмами, FMHY", { openSection(Section.MOVIES) }),
            Row.Item("Телевидение", "Россия, iptv-org", { openSection(Section.TV) }),
            Row.Item("Камеры Щецина", "Прямой эфир", { openSection(Section.CAM) }),
            Row.Item("Избранное", "Сохранённые каналы", { openSection(Section.FAV) })
        ))
    }

    private fun showMovies() {
        status.text = "Кинотека. OK открывает сайт."
        val q = query.lowercase()
        val rows = sites.filter { q.isBlank() || it.first.lowercase().contains(q) }.map { (name, url) ->
            Row.Item(name, url.removePrefix("https://").removePrefix("http://"), {
                startActivity(Intent(this, WebActivity::class.java).apply {
                    putExtra("url", url)
                    putExtra("title", name)
                    putExtra("capture", false)
                })
            })
        }
        adapter.submit(if (rows.isEmpty()) listOf(Row.Head("Ничего не найдено")) else rows)
    }

    private fun loadTv() {
        status.text = "Загружаю российские каналы…"
        job?.cancel()
        job = scope.launch {
            try {
                val loaded = withContext(Dispatchers.IO) { loadM3u(ruPlaylist) }
                channels = loaded
                tvLimit = 80
                if (section == Section.TV) showTv()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) return@launch
                status.text = e.message ?: "Плейлист не загрузился"
                adapter.submit(listOf(Row.Head(status.text.toString())))
            }
        }
    }

    private fun showTv() {
        val q = query.lowercase()
        val fav = favorites()
        var arr = channels.filter { q.isBlank() || it.name.lowercase().contains(q) || it.group.lowercase().contains(q) }
        status.text = "Каналов: ${arr.size}. OK — смотреть. Удержание OK — избранное."
        val rows = mutableListOf<Row>()
        if (arr.size > tvLimit) {
            val hidden = arr.size - tvLimit
            arr = arr.take(tvLimit)
            rows += arr.map { channelRow(it, fav) }
            rows += Row.Item("Показать ещё", "$hidden скрыто", {
                tvLimit += 80
                showTv()
            })
        } else {
            rows += arr.map { channelRow(it, fav) }
        }
        if (rows.isEmpty()) rows += Row.Head(if (channels.isEmpty()) "Список ещё грузится" else "Ничего не найдено")
        adapter.submit(rows)
    }

    private fun showCams() {
        status.text = "Камеры Щецина. Поток откроется в плеере."
        val q = query.lowercase()
        adapter.submit(cameras.filter { q.isBlank() || it.first.lowercase().contains(q) }.map { (name, url) ->
            Row.Item(name, "Щецин", {
                startActivity(Intent(this, WebActivity::class.java).apply {
                    putExtra("url", url)
                    putExtra("title", name)
                    putExtra("capture", true)
                })
            })
        })
    }

    private fun showFav() {
        val fav = favorites()
        val rows = channels.filter { fav.contains(it.name) }.map { channelRow(it, fav) }
        status.text = if (rows.isEmpty()) "В избранном пусто. На ТВ удерживайте OK на канале." else "Избранные каналы"
        adapter.submit(if (rows.isEmpty()) listOf(Row.Head("Пока ничего не сохранено")) else rows)
    }

    private fun channelRow(c: Channel, fav: Set<String>): Row.Item {
        val star = if (fav.contains(c.name)) "\u2605 " else ""
        return Row.Item("$star${c.name}", c.group.ifBlank { "Россия" }, {
            play(c.name, c.url)
        }, {
            toggleFav(c.name)
        })
    }

    private fun play(title: String, url: String) {
        startActivity(Intent(this, PlayerActivity::class.java).apply {
            putExtra("title", title)
            putExtra("url", url)
        })
    }

    private fun favorites(): Set<String> {
        return getSharedPreferences("kinodom", Context.MODE_PRIVATE)
            .getStringSet("fav", emptySet())
            ?.toSet()
            ?: emptySet()
    }

    private fun toggleFav(name: String) {
        val prefs = getSharedPreferences("kinodom", Context.MODE_PRIVATE)
        val next = favorites().toMutableSet()
        if (!next.add(name)) next.remove(name)
        prefs.edit().putStringSet("fav", next).apply()
        render()
    }

    private fun loadM3u(url: String): List<Channel> {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 25000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "KinodomTV/2.1")
        }
        conn.inputStream.use { input ->
            val reader = BufferedReader(InputStreamReader(input, Charsets.UTF_8))
            val out = ArrayList<Channel>(512)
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
            if (section != Section.HOME) {
                openSection(Section.HOME)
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
        textSize = 12f
        setTextColor(Color.parseColor("#9ba8bb"))
        gravity = Gravity.CENTER
        setPadding(dp(4), dp(10), dp(4), dp(10))
        isFocusable = true
        isClickable = true
        background = focusDrawable("#0b0f18", "#3979ff")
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
                    tv.setOnLongClickListener {
                        row.long?.invoke()
                        row.long != null
                    }
                }
            }
        }

        inner class Holder(val view: TextView) : RecyclerView.ViewHolder(view)
    }
}
