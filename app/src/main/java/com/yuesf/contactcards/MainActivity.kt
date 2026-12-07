package com.yuesf.contactcards

import android.Manifest
import android.content.Intent
import android.provider.ContactsContract
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.yuesf.contactcards.data.CallLogEntry
import com.yuesf.contactcards.data.CallLogRepository
import com.yuesf.contactcards.data.Contact
import com.yuesf.contactcards.data.ContactRepository
import com.yuesf.contactcards.databinding.ActivityMainBinding
import com.yuesf.contactcards.ui.CallLogAdapter
import com.yuesf.contactcards.ui.ContactAdapter
import com.yuesf.contactcards.ui.MatchAdapter
import com.yuesf.contactcards.ui.ContactDividerDecoration
import com.yuesf.contactcards.ui.FavoriteAdapter
import com.yuesf.contactcards.ui.StickyHeaderDecoration
import com.yuesf.contactcards.util.PhoneNumbers
import com.yuesf.contactcards.util.Pinyin

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var contactAdapter: ContactAdapter
    private lateinit var favoriteAdapter: FavoriteAdapter
    private lateinit var callLogAdapter: CallLogAdapter
    private lateinit var matchAdapter: MatchAdapter

    private var contacts: List<Contact> = emptyList()
    private var callLog: List<CallLogEntry> = emptyList()
    private var t9Index: Map<Long, String> = emptyMap()
    private var loadedOnce = false

    private val dialBuffer = StringBuilder()
    private var currentTab = TAB_DIAL

    /** 拨号盘是否收起。原版收起后号码和匹配结果都留着，只是键盘整块消失、列表铺满。 */
    private var keypadCollapsed = false

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { loadAll() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupContactList()
        setupSearch()
        setupBottomNav()
        setupKeypad()
        setupDialActions()
        showEmpty(false)

        // 原版打开就停在「电话」页（通话记录 + 键盘），不是联系人页。
        selectTab(TAB_DIAL)

        if (hasContactPermission()) {
            loadAll()
        } else {
            requestPermissions()
        }
    }

    override fun onResume() {
        super.onResume()
        if (loadedOnce) loadAll()
    }

    private fun requestPermissions() {
        permissionLauncher.launch(
            arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.READ_CALL_LOG),
        )
    }

    private fun hasContactPermission() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED

    // ---------------- 联系人页 ----------------

    private fun setupContactList() {
        contactAdapter = ContactAdapter(
            onContactClick = { openDetail(it.id) },
            onSpecialClick = { kind ->
                val text = if (kind == ContactAdapter.SPECIAL_GROUP) "群组（示例未实现）" else "我的名片（示例未实现）"
                Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
            },
        )
        binding.rvContacts.layoutManager = LinearLayoutManager(this)
        binding.rvContacts.adapter = contactAdapter
        binding.rvContacts.addItemDecoration(StickyHeaderDecoration(contactAdapter))
        binding.rvContacts.addItemDecoration(ContactDividerDecoration(this))
        binding.rvContacts.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) {
                val position = (rv.layoutManager as LinearLayoutManager).findFirstVisibleItemPosition()
                // 首个可见项可能是「群组 / 我的名片」这类特殊行，取不到字母时保持原高亮，不要清空
                contactAdapter.letterAt(position)?.let { binding.indexBar.setActive(it) }
            }
        })

        binding.indexBar.onLetterSelected = { letter ->
            binding.indexBar.setActive(letter)
            binding.rvContacts.scrollToPosition(contactAdapter.positionOfLetter(letter))
        }

        favoriteAdapter = FavoriteAdapter(onOpen = { openDetail(it.id) })
        binding.rvFavorites.layoutManager = LinearLayoutManager(this)
        binding.rvFavorites.adapter = favoriteAdapter
        binding.btnFavoriteFab.setOnClickListener {
            selectTab(TAB_CONTACTS)
            Toast.makeText(this, "在联系人详情里点「收藏」，这里就会出现", Toast.LENGTH_SHORT).show()
        }

        binding.btnMore.setOnClickListener {
            Toast.makeText(this, "同一份代码里的更多入口", Toast.LENGTH_SHORT).show()
        }

        binding.btnAddContact.setOnClickListener {
            if (!hasContactPermission()) {
                requestPermissions()
                return@setOnClickListener
            }
            val intent = Intent(Intent.ACTION_INSERT).setType(ContactsContract.Contacts.CONTENT_TYPE)
            runCatching { startActivity(intent) }.onFailure {
                Toast.makeText(this, "系统没有可用的联系人编辑器", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun setupSearch() {
        binding.etSearch.doAfterTextChanged { text ->
            contactAdapter.submit(contacts, text?.toString().orEmpty())
            // 搜索时把新增按钮收起来，避免挡住结果
            binding.btnAddContact.visibility =
                if (text.isNullOrBlank()) View.VISIBLE else View.GONE
        }
    }

    // ---------------- 页签 ----------------

    private fun setupBottomNav() {
        binding.navTabDial.setOnClickListener { selectTab(TAB_DIAL) }
        binding.navTabContacts.setOnClickListener { selectTab(TAB_CONTACTS) }
        binding.navTabFavorites.setOnClickListener { selectTab(TAB_FAVORITES) }
    }

    private fun selectTab(tab: Int) {
        currentTab = tab
        binding.pageContacts.visibility = if (tab == TAB_CONTACTS) View.VISIBLE else View.GONE
        binding.pageDial.visibility = if (tab == TAB_DIAL) View.VISIBLE else View.GONE
        binding.pageFavorites.visibility = if (tab == TAB_FAVORITES) View.VISIBLE else View.GONE

        val accent = ContextCompat.getColor(this, R.color.accent)
        val normal = ContextCompat.getColor(this, R.color.nav_unselected)
        // 原版选中态用实心图标、未选中用线框，光改颜色不够。
        val dialOn = tab == TAB_DIAL
        val contactsOn = tab == TAB_CONTACTS
        val favoritesOn = tab == TAB_FAVORITES

        binding.ivNavDial.setImageResource(
            if (dialOn) R.drawable.ic_nav_phone else R.drawable.ic_nav_phone_outline,
        )
        binding.ivNavDial.imageTintList = ColorStateList.valueOf(if (dialOn) accent else normal)
        binding.tvNavDial.setTextColor(if (dialOn) accent else normal)

        binding.ivNavContacts.setImageResource(
            if (contactsOn) R.drawable.ic_nav_contacts_filled else R.drawable.ic_nav_contacts,
        )
        binding.ivNavContacts.imageTintList = ColorStateList.valueOf(if (contactsOn) accent else normal)
        binding.tvNavContacts.setTextColor(if (contactsOn) accent else normal)

        binding.ivNavFavorites.setImageResource(
            if (favoritesOn) R.drawable.ic_star_filled else R.drawable.ic_star,
        )
        binding.ivNavFavorites.imageTintList = ColorStateList.valueOf(if (favoritesOn) accent else normal)
        binding.tvNavFavorites.setTextColor(if (favoritesOn) accent else normal)

        // 收起态只有停在电话页时才露「展开拨号盘」按钮
        updateShowKeypadButton()
    }

    // ---------------- 电话页 ----------------

    private fun setupKeypad() {
        val specs = listOf(
            // 原版 1 键下方不是字母，是一条小图标（两个圈 + 底横线）
            '1' to "", '2' to "ABC", '3' to "DEF",
            '4' to "GHI", '5' to "JKL", '6' to "MNO",
            '7' to "PQRS", '8' to "TUV", '9' to "WXYZ",
            '*' to "(P)", '0' to "+", '#' to "(W)",
        )

        specs.chunked(3).forEach { rowSpecs ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(72),
                )
            }
            rowSpecs.forEach { (digit, letters) ->
                val cell = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
                    isClickable = true
                    setOnClickListener { appendDigit(digit) }
                }

                val tvDigit = TextView(this).apply {
                    text = digit.toString()
                    textSize = 26f
                    includeFontPadding = false
                    gravity = Gravity.CENTER
                    setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_primary))
                }

                val tvLetters = TextView(this).apply {
                    text = letters
                    if (digit == '1') {
                        // 原版这里是语音信箱小图标，尺寸比字母行矮
                        layoutParams = LinearLayout.LayoutParams(dp(12), dp(5))
                        setBackgroundResource(R.drawable.ic_voicemail_mini)
                    }
                    textSize = 10.5f
                    includeFontPadding = false
                    gravity = Gravity.CENTER
                    setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_tertiary))
                    setPadding(0, dp(2), 0, 0)
                }

                cell.addView(tvDigit)
                cell.addView(tvLetters)
                row.addView(cell)

                if (digit == '0') {
                    cell.setOnLongClickListener {
                        appendChar('+')
                        true
                    }
                }
            }
            binding.keypad.addView(row)
        }
    }

    private fun setupDialActions() {
        binding.btnDial.setOnClickListener { dial() }

        binding.btnBackspace.setOnClickListener { backspace() }
        binding.btnBackspace.setOnLongClickListener {
            if (dialBuffer.isNotEmpty()) {
                dialBuffer.setLength(0)
                refreshDialState()
            }
            true
        }

        // 键盘最左那颗点阵按钮是「收起拨号盘」，不是 T9 切换。
        binding.btnToggleKeypad.setOnClickListener { setKeypadCollapsed(true) }
        binding.btnShowKeypad.setOnClickListener { setKeypadCollapsed(false) }

        binding.btnDialMore.setOnClickListener {
            Toast.makeText(this, "通话记录的更多操作", Toast.LENGTH_SHORT).show()
        }

        callLogAdapter = CallLogAdapter(
            onCall = { entry -> startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${entry.number}"))) },
            onInfo = { entry ->
                val id = entry.contactId
                if (id != null) {
                    openDetail(id)
                } else {
                    Toast.makeText(
                        this,
                        "${entry.number}\n${entry.location ?: getString(R.string.not_in_contacts)}",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            },
        )
        binding.rvCallLog.layoutManager = LinearLayoutManager(this)
        binding.rvCallLog.adapter = callLogAdapter

        matchAdapter = MatchAdapter(onOpen = { openDetail(it.id) })
        binding.rvMatch.layoutManager = LinearLayoutManager(this)
        binding.rvMatch.adapter = matchAdapter

        binding.tvCallLogEmpty.setOnClickListener {
            if (!CallLogRepository.hasPermission(this)) requestPermissions()
        }
    }

    /** 九宫格按钮：在「数字大、字母小」和「字母大、数字小」之间切换。 */
    /**
     * 收起 / 展开拨号盘。
     *
     * 原版行为（FNE-AN00 实测）：
     * - 收起后键盘整块消失，通话记录铺满，「电话」标题和已输入的号码都保持原样；
     * - 右下角浮出 48dp 白色圆形按钮，再点一下键盘回来；
     * - 状态在页签之间保持（切走再回来仍是收起态）。
     */
    private fun setKeypadCollapsed(collapsed: Boolean) {
        keypadCollapsed = collapsed
        binding.keypadPanel.visibility = if (collapsed) View.GONE else View.VISIBLE
        binding.btnToggleKeypad.contentDescription =
            getString(if (collapsed) R.string.expand_keypad else R.string.collapse_keypad)
        updateShowKeypadButton()
    }

    private fun updateShowKeypadButton() {
        val show = keypadCollapsed && currentTab == TAB_DIAL
        binding.btnShowKeypad.visibility = if (show) View.VISIBLE else View.GONE
    }

    private fun appendDigit(digit: Char) {
        if (dialBuffer.length >= 20) return
        appendChar(digit)
    }

    private fun appendChar(ch: Char) {
        dialBuffer.append(ch)
        refreshDialState()
    }

    private fun backspace() {
        if (dialBuffer.isEmpty()) return
        dialBuffer.setLength(dialBuffer.length - 1)
        refreshDialState()
    }

    private fun dial() {
        val number = dialBuffer.toString()
        val uri = if (number.isEmpty()) Uri.parse("tel:") else Uri.parse("tel:$number")
        startActivity(Intent(Intent.ACTION_DIAL, uri))
    }

    /** 输入为空 → 通话记录；有输入 → 大号码 + 号码匹配列表。 */
    private fun refreshDialState() {
        val typed = dialBuffer.toString()
        val hasInput = typed.isNotEmpty()

        binding.tvDialTitle.visibility = if (hasInput) View.GONE else View.VISIBLE
        // 原版进输入态后标题和右上角三点一起让位，只留号码
        binding.btnDialMore.visibility = if (hasInput) View.GONE else View.VISIBLE
        binding.tvDialNumber.visibility = if (hasInput) View.VISIBLE else View.GONE
        binding.tvDialNumber.text = typed

        binding.rvCallLog.visibility = if (hasInput) View.GONE else View.VISIBLE
        binding.rvMatch.visibility = if (hasInput) View.VISIBLE else View.GONE

        if (hasInput) {
            binding.tvCallLogEmpty.visibility = View.GONE
            matchAdapter.submit(findMatches(typed), typed)
        } else {
            updateCallLogEmpty()
        }
    }

    private fun updateCallLogEmpty() {
        val show = callLog.isEmpty()
        binding.tvCallLogEmpty.visibility = if (show) View.VISIBLE else View.GONE
        if (!show) return
        binding.tvCallLogEmpty.text = if (CallLogRepository.hasPermission(this)) {
            getString(R.string.call_log_empty)
        } else {
            getString(R.string.call_log_permission_tip) + "（点击授权）"
        }
    }

    private fun findMatches(typed: String): List<MatchAdapter.Row> {
        val strict = ArrayList<MatchAdapter.Row>()
        val loose = ArrayList<MatchAdapter.Row>()
        val digitsOnly = typed.all { it.isDigit() }
        for (contact in contacts) {
            val exact = contact.phones.firstOrNull {
                PhoneNumbers.digits(it.number).contains(typed)
            }
            if (exact != null) {
                strict.add(MatchAdapter.Row(contact, exact.number))
                continue
            }
            // 数字模式同时按 T9 首字母搜（安爸 → 22）；含 * # 时不做 T9 匹配。
            if (digitsOnly) {
                val t9 = t9Index[contact.id]
                if (t9 != null && t9.startsWith(typed)) {
                    strict.add(MatchAdapter.Row(contact, contact.primaryNumber))
                    continue
                }
            }
            val fuzzy = contact.phones.firstOrNull { PhoneNumbers.looseMatch(it.number, typed) }
            if (fuzzy != null) loose.add(MatchAdapter.Row(contact, fuzzy.number))
        }
        return (strict + loose).take(60)
    }

    /** 收藏优先，然后按通话次数补齐，与原版「常用」的顺序一致。 */
    private fun buildFrequent(contacts: List<Contact>, logs: List<com.yuesf.contactcards.data.CallLogEntry>): List<Contact> {
        val byId = contacts.associateBy { it.id }
        val starred = contacts.filter { it.starred }
        val seen = starred.mapNotNull { it.id }.toHashSet()

        val counts = HashMap<Long, Int>()
        for (entry in logs) {
            val id = entry.contactId ?: continue
            counts[id] = (counts[id] ?: 0) + 1
        }
        val frequent = counts.entries
            .filter { it.key !in seen && byId.containsKey(it.key) }
            .sortedByDescending { it.value }
            .mapNotNull { byId[it.key] }
            .take(24 - starred.size.coerceAtMost(24))

        return starred + frequent
    }

    // ---------------- 数据 ----------------

    private fun loadAll() {
        Thread {
            try {
                val loaded = ContactRepository.loadAll(applicationContext)
                val logs = CallLogRepository.load(applicationContext, loaded)
                val t9 = loaded.associate { it.id to Pinyin.t9Of(it.name) }
                runOnUiThread {
                    loadedOnce = true
                    contacts = loaded
                    callLog = logs
                    t9Index = t9
                    binding.tvCount.text = "${loaded.size} 个联系人"
                    contactAdapter.submit(loaded, binding.etSearch.text?.toString().orEmpty())
                    // 原版这页叫「常用」：收藏的排前面，再接按通话频次挑出来的号码。
                    val favorites = buildFrequent(loaded, logs)
                    favoriteAdapter.submit(favorites)
                    binding.tvFavoritesEmpty.visibility =
                        if (favorites.isEmpty()) View.VISIBLE else View.GONE
                    callLogAdapter.submit(logs)
                    showEmpty(loaded.isEmpty())
                    binding.indexBar.setActive(loaded.firstOrNull()?.letter)
                    refreshDialState()
                }
            } catch (t: Throwable) {
                val file = java.io.File(filesDir, "error.txt")
                file.writeText(t.stackTraceToString())
                runOnUiThread {
                    binding.tvEmpty.visibility = View.VISIBLE
                    binding.tvEmpty.text = t.toString()
                }
            }
        }.start()
    }

    private fun showEmpty(show: Boolean) {
        binding.tvEmpty.visibility = if (show) View.VISIBLE else View.GONE
        if (show) {
            binding.tvEmpty.setText(
                if (hasContactPermission()) "通讯录里还没有联系人" else getString(R.string.permission_tip) + "（点击授权）",
            )
            binding.tvEmpty.setOnClickListener {
                if (!hasContactPermission()) requestPermissions()
            }
        }
    }

    private fun openDetail(id: Long) {
        startActivity(ContactDetailActivity.intent(this, id))
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val TAB_DIAL = 0
        private const val TAB_CONTACTS = 1
        private const val TAB_FAVORITES = 2
    }
}
