package com.yuesf.contactcards

import android.Manifest
import android.content.Intent
import android.provider.ContactsContract
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.RippleDrawable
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
import com.yuesf.contactcards.data.SimSlots
import com.yuesf.contactcards.databinding.ActivityMainBinding
import com.yuesf.contactcards.ui.CallLogAdapter
import com.yuesf.contactcards.ui.ContactAdapter
import com.yuesf.contactcards.ui.MatchAdapter
import com.yuesf.contactcards.ui.ContactDividerDecoration
import com.yuesf.contactcards.ui.FavoriteAdapter
import com.yuesf.contactcards.ui.StickyHeaderDecoration
import com.yuesf.contactcards.util.CallLauncher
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

    /** 可打电话的卡：槽位 + 运营商名。双卡时键盘底部要拆成两个胶囊，一个键一张卡。 */
    private var sims: List<Pair<Int, String>> = emptyList()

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
            arrayOf(
                Manifest.permission.READ_CONTACTS,
                Manifest.permission.READ_CALL_LOG,
                Manifest.permission.READ_PHONE_STATE,
                Manifest.permission.CALL_PHONE,
            ),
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

    /**
     * 键行高度按键宽算，不写死 72dp。
     *
     * 原版（FNE-AN00，423dp 宽）键是 129×71dp，宽高比 1.82:1，作为宽屏基准。
     * 窄屏（PZ261A 369dp）按 1.82 算是 61dp，键盘仍占屏高 42%、列表只剩四行；
     * 用户要求再压，比例放到 2.0 → 55dp，键盘 322dp、占屏 39%。
     *
     * 宽屏不跟着变：那里有原版可比，1.82 是实测得来的，动了还原度就掉了。
     */
    private fun keyRowHeightPx(): Int {
        val dm = resources.displayMetrics
        val screenDp = dm.widthPixels / dm.density
        val keyWidthDp = (screenDp - 36f) / 3f      // 面板左右各 18dp padding
        val ratio = if (screenDp < 400f) 2.0f else 1.82f
        val rowDp = (keyWidthDp / ratio).coerceIn(48f, 72f)
        return (rowDp * dm.density).toInt()
    }

    /**
     * 圆形按压涟漪。
     *
     * 遮罩直径取 cell 的**短边**，再用 InsetDrawable 居中收成圆：
     * 数字键是横矩形（窄屏 361×180px），oval 直接铺满会成横椭圆；
     * 退格容器是竖矩形（48×72dp = 156×234px），直接铺就更夸张，会成竖椭圆、压到旁边的胶囊上。
     * 取短边后两者都是正圆，观感一致。
     */
    private fun keyRipple(cellWidth: Int, cellHeight: Int): RippleDrawable {
        val mask = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.WHITE)
        }
        val d = minOf(cellWidth, cellHeight)
        val insetX = ((cellWidth - d) / 2f).toInt().coerceAtLeast(0)
        val insetY = ((cellHeight - d) / 2f).toInt().coerceAtLeast(0)
        return RippleDrawable(
            ColorStateList.valueOf(0x1F000000),
            null,
            InsetDrawable(mask, insetX, insetY, insetX, insetY),
        )
    }

    private fun setupKeypad() {
        val specs = listOf(
            // 原版 1 键下方不是字母，是一条小图标（两个圈 + 底横线）
            '1' to "", '2' to "ABC", '3' to "DEF",
            '4' to "GHI", '5' to "JKL", '6' to "MNO",
            '7' to "PQRS", '8' to "TUV", '9' to "WXYZ",
            '*' to "(P)", '0' to "+", '#' to "(W)",
        )

        val rowHeight = keyRowHeightPx()
        val cellWidth = (resources.displayMetrics.widthPixels - dp(36)) / 3
        specs.chunked(3).forEach { rowSpecs ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    rowHeight,
                )
            }
            rowSpecs.forEach { (digit, letters) ->
                val cell = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
                    isClickable = true
                    background = keyRipple(cellWidth, rowHeight)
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
        refreshSimButtons()

        // 退格和九宫格都给个和数字键一致的圆形按压反馈 —— 这两个原来完全没反馈，
        // 按下去屏幕没反应，手感上就分不清「没按到」还是「按了没生效」。
        // 退格容器 48x72dp、九宫格容器 67x72dp，圆按短边取直径。
        binding.btnBackspace.background = keyRipple(dp(48), dp(72))
        binding.btnToggleKeypad.background = keyRipple(dp(67), dp(72))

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
            onCall = { entry -> fillNumber(entry.number) },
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

        matchAdapter = MatchAdapter(
            onOpenContact = { openDetail(it.id) },
            onOpenNumber = { row ->
                // 纯号码项（只在通话记录里）：原版也只是把号码填到输入框，不拨
                fillNumber(row.number)
            },
        )
        binding.rvMatch.layoutManager = LinearLayoutManager(this)
        binding.rvMatch.adapter = matchAdapter

        binding.tvCallLogEmpty.setOnClickListener {
            if (!CallLogRepository.hasPermission(this)) requestPermissions()
        }
    }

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

    /**
     * 按当前卡数重建底部拨号键。
     *
     * 单卡：一个绿色圆形键，点了直接拨。
     * 双卡：拆成两个胶囊（原版就是这样），一个键固定一张卡，点了就用那张卡拨 ——
     * 所以「输入号码后直接拨打」和「选卡」是同一个动作，不用再弹框。
     */
    private fun refreshSimButtons() {
        sims = SimSlots.carriers(this)
        val dual = sims.size > 1

        binding.btnDial.visibility = if (dual) View.GONE else View.VISIBLE
        binding.dialDual.visibility = if (dual) View.VISIBLE else View.GONE

        if (dual) {
            val (slot1, name1) = sims[0]
            val (slot2, name2) = sims[1]
            binding.tvCarrierSim1.text = name1
            binding.tvCarrierSim2.text = name2
            binding.btnDialSim1.setOnClickListener { dial(slot1) }
            binding.btnDialSim2.setOnClickListener { dial(slot2) }
            fitPillWidth()
        }

        binding.btnDial.setOnClickListener { dial(sims.firstOrNull()?.first ?: SimSlots.UNKNOWN) }
    }

    /**
     * 双卡胶囊宽度自适应。
     *
     * 原版（FNE-AN00，423dp 宽）一个胶囊 127dp，左边到九宫格 17dp、右边到退格 14dp ——
     * 那是「刚好塞满」，靠容器重叠实现的。换到窄屏（PZ261A 是 369dp）原尺寸就放不下：
     * 两个胶囊 273dp + 两侧按钮直接顶在一起，退格压在胶囊上。
     *
     * 按两侧按钮的实际内边缘算可用区（九宫格图标右边 59dp、退格图标左边 屏宽-62.5dp），
     * 各留 14dp 空隙，再扣中间 19dp 间距：
     *
     *   pillDp = (屏宽 - 168.5) / 2
     *
     * 423dp 得 127.25 ≈ 原版 127dp；369dp 得 100.25dp。上限仍然卡 127dp。
     */
    private fun fitPillWidth() {
        val dm = resources.displayMetrics
        val screenDp = dm.widthPixels / dm.density
        val pillDp = minOf(127f, (screenDp - 168.5f) / 2f).coerceAtLeast(80f)
        val w = (pillDp * dm.density).toInt()
        listOf(binding.btnDialSim1, binding.btnDialSim2).forEach { pill ->
            pill.layoutParams = pill.layoutParams.apply { width = w }
        }
        // 运营商名跟着缩，否则「中国联通」会把胶囊撑出圆角范围
        val textMax = (pillDp - 30f).coerceAtLeast(40f)
        listOf(binding.tvCarrierSim1, binding.tvCarrierSim2).forEach { tv ->
            tv.maxWidth = (textMax * dm.density).toInt()
        }
    }

    private fun dial(slot: Int) {
        val number = dialBuffer.toString()
        // 本来就在拨号页，空号码没有可拨的东西。
        if (number.isBlank()) return
        CallLauncher.place(this, number, slot)
    }

    /**
     * 点通话记录 / 匹配列表里的号码：照原版**只把号码填进输入框**，不拨号、不弹选卡框。
     *
     * 原版（FNE-AN00 实测）点记录后顶部变成大号号码，下方换成匹配列表，键盘保持不变；
     * 拨号动作只能由底部胶囊（双卡）或圆形键（单卡）发起 —— 那里才知道该走哪张卡。
     */
    private fun fillNumber(number: String) {
        val digits = number.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
        if (digits.isEmpty()) return
        dialBuffer.setLength(0)
        dialBuffer.append(digits.take(20))
        refreshDialState()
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

    /**
     * 键盘输入时的匹配：**通讯录 + 通话记录一起查**，规则照原版实测。
     *
     * 1. 号码只做**连续包含**（`15255643145`.contains(`5564`)）。原版不做跳字：
     *    输入 `154` 时 `152 5564 3145`（1-5-4 顺序但不连续）不会出现，实测确认。
     * 2. 号码不中时按姓名全拼的 T9 码做**子串**匹配（蔡森林 → caisenlin → 224736546，输入 22 命中；
     *    张智博 → zhangzhibo → 9426442646，输入 26 命中 ZHANG 里的 AN）。不是首字母前缀。
     * 3. 通讯录结果排在通话记录之前（各自保持原有顺序：通讯录按拼音、通话记录按时间倒序）。
     * 4. 通话记录里属于已命中联系人的号码不再重复出现。
     */
    private fun findMatches(typed: String): List<MatchAdapter.Row> {
        if (typed.isEmpty()) return emptyList()
        val digitsOnly = typed.all { it.isDigit() }

        val fromContacts = ArrayList<MatchAdapter.Row>()
        val covered = HashSet<String>()

        for (contact in contacts) { // contacts 已按拼音全拼排好
            val byNumber = contact.phones.firstOrNull {
                PhoneNumbers.digits(it.number).contains(typed)
            }
            if (byNumber != null) {
                fromContacts.add(
                    MatchAdapter.Row(contact, contact.name, byNumber.number, byNumber.number),
                )
                // 只把「实际显示出来的这一个号码」记进去。
                // 之前把联系人的所有号码都塞进去，导致同名下的其它号码被吞掉：
                // 输入 154 时 `021 5416 3298` 属于某个已显示联系人，于是这条通话记录再也没出现，
                // 而原版是照常列出来的。
                covered.add(PhoneNumbers.digits(byNumber.number))
                continue
            }
            // 姓名 T9 只在纯数字输入时有意义（含 * # 时不匹配姓名）
            if (digitsOnly) {
                val t9 = t9Index[contact.id]
                if (t9 != null && t9.contains(typed)) {
                    fromContacts.add(
                        MatchAdapter.Row(contact, contact.name, contact.primaryNumber, contact.primaryNumber),
                    )
                    covered.add(PhoneNumbers.digits(contact.primaryNumber))
                }
            }
        }

        val fromLogs = ArrayList<MatchAdapter.Row>()
        val seen = HashSet<String>()
        for (entry in callLog) { // callLog 已按时间倒序
            val digits = PhoneNumbers.digits(entry.number)
            if (!digits.contains(typed)) continue
            if (digits in covered) continue
            if (!seen.add(digits)) continue
            fromLogs.add(
                MatchAdapter.Row(
                    contact = null,
                    primary = PhoneNumbers.format(entry.number),
                    number = entry.number,
                    secondary = entry.location?.takeIf { it.isNotBlank() }
                        ?: getString(R.string.location_unknown),
                ),
            )
        }

        return (fromContacts + fromLogs).take(60)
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
                    callLogAdapter.submit(
                        logs.take(CALL_LOG_DISPLAY_LIMIT),
                        SimSlots.isDualSim(this@MainActivity),
                    )
                    // 授权 READ_PHONE_STATE 之后才会拿到卡，这里补一次刷新。
                    refreshSimButtons()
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

        /** 通话记录列表只渲染最近这么多条；键盘匹配用的是全量（数据层不截断）。 */
        private const val CALL_LOG_DISPLAY_LIMIT = 300
    }
}
