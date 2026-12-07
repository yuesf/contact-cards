package com.yuesf.contactcards

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.yuesf.contactcards.data.Contact
import com.yuesf.contactcards.data.ContactRepository
import com.yuesf.contactcards.databinding.ActivityMainBinding
import com.yuesf.contactcards.ui.ContactAdapter
import com.yuesf.contactcards.ui.StickyHeaderDecoration

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var adapter: ContactAdapter
    private lateinit var favoriteAdapter: ContactAdapter

    private var contacts: List<Contact> = emptyList()
    private var loadedOnce = false
    private val dialBuffer = StringBuilder()
    private var currentTab = TAB_CONTACTS

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                loadContacts()
            } else {
                showEmpty(true)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupContactList()
        setupSearch()
        setupBottomNav()
        setupKeypad()
        showEmpty(false)

        if (hasContactPermission()) {
            loadContacts()
        } else {
            permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
        }
    }

    override fun onResume() {
        super.onResume()
        // 从详情页改过收藏状态后回来要刷新，首次启动由 onCreate 负责加载。
        if (loadedOnce && hasContactPermission()) loadContacts()
    }

    private fun hasContactPermission() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED

    private fun setupContactList() {
        adapter = ContactAdapter(
            onContactClick = { openDetail(it.id) },
            onSpecialClick = { kind ->
                val text = if (kind == ContactAdapter.SPECIAL_GROUP) "群组（示例未实现）" else "我的名片（示例未实现）"
                Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
            },
        )
        binding.rvContacts.layoutManager = LinearLayoutManager(this)
        binding.rvContacts.adapter = adapter
        binding.rvContacts.addItemDecoration(StickyHeaderDecoration(adapter))
        binding.rvContacts.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) {
                val position = (rv.layoutManager as LinearLayoutManager).findFirstVisibleItemPosition()
                binding.indexBar.setActive(adapter.letterAt(position))
            }
        })

        binding.indexBar.onLetterSelected = { letter ->
            binding.indexBar.setActive(letter)
            binding.rvContacts.scrollToPosition(adapter.positionOfLetter(letter))
        }

        favoriteAdapter = ContactAdapter(
            onContactClick = { openDetail(it.id) },
            onSpecialClick = { },
        ).apply { showSpecialRows = false }
        binding.rvFavorites.layoutManager = LinearLayoutManager(this)
        binding.rvFavorites.adapter = favoriteAdapter

        binding.btnMore.setOnClickListener {
            Toast.makeText(this, "同一份代码里的更多入口", Toast.LENGTH_SHORT).show()
        }
    }

    private fun setupSearch() {
        binding.etSearch.doAfterTextChanged { text ->
            adapter.submit(contacts, text?.toString().orEmpty())
        }
    }

    private fun setupBottomNav() {
        binding.navTabDial.setOnClickListener { selectTab(TAB_DIAL) }
        binding.navTabContacts.setOnClickListener { selectTab(TAB_CONTACTS) }
        binding.navTabFavorites.setOnClickListener { selectTab(TAB_FAVORITES) }
        selectTab(TAB_CONTACTS)
    }

    private fun selectTab(tab: Int) {
        currentTab = tab
        binding.pageContacts.visibility = if (tab == TAB_CONTACTS) View.VISIBLE else View.GONE
        binding.pageDial.visibility = if (tab == TAB_DIAL) View.VISIBLE else View.GONE
        binding.pageFavorites.visibility = if (tab == TAB_FAVORITES) View.VISIBLE else View.GONE

        val accent = ContextCompat.getColor(this, R.color.accent)
        val normal = ContextCompat.getColor(this, R.color.nav_unselected)
        binding.ivNavDial.imageTintList = ColorStateList.valueOf(if (tab == TAB_DIAL) accent else normal)
        binding.tvNavDial.setTextColor(if (tab == TAB_DIAL) accent else normal)
        binding.ivNavContacts.imageTintList = ColorStateList.valueOf(if (tab == TAB_CONTACTS) accent else normal)
        binding.tvNavContacts.setTextColor(if (tab == TAB_CONTACTS) accent else normal)
        binding.ivNavFavorites.imageTintList = ColorStateList.valueOf(if (tab == TAB_FAVORITES) accent else normal)
        binding.tvNavFavorites.setTextColor(if (tab == TAB_FAVORITES) accent else normal)
    }

    private fun setupKeypad() {
        val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "0", "#")
        keys.chunked(3).forEach { rowKeys ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            rowKeys.forEach { key ->
                val cell = FrameLayout(this)
                val keyView = TextView(this).apply {
                    text = key
                    textSize = 24f
                    gravity = Gravity.CENTER
                    setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_primary))
                    background = ContextCompat.getDrawable(this@MainActivity, R.drawable.bg_key)
                    isClickable = true
                    setOnClickListener {
                        dialBuffer.append(key)
                        binding.tvDialNumber.text = dialBuffer.toString()
                    }
                    setOnLongClickListener {
                        if (key == "0") {
                            dialBuffer.append('+')
                            binding.tvDialNumber.text = dialBuffer.toString()
                            true
                        } else {
                            false
                        }
                    }
                }
                val size = dp(62)
                cell.addView(keyView, FrameLayout.LayoutParams(size, size, Gravity.CENTER))
                val cellParams = LinearLayout.LayoutParams(0, dp(72), 1f)
                row.addView(cell, cellParams)
            }
            binding.keypad.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }

        binding.btnDial.setOnClickListener {
            val number = dialBuffer.toString()
            if (number.isEmpty()) {
                Toast.makeText(this, "请输入号码", Toast.LENGTH_SHORT).show()
            } else {
                startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")))
            }
        }
    }

    private fun loadContacts() {
        Thread {
            try {
                val loaded = ContactRepository.loadAll(applicationContext)
                runOnUiThread {
                    loadedOnce = true
                    contacts = loaded
                    binding.tvCount.text = "${loaded.size} 个联系人"
                    adapter.submit(loaded, binding.etSearch.text?.toString().orEmpty())
                    favoriteAdapter.submit(loaded.filter { it.starred })
                    showEmpty(loaded.isEmpty())
                    binding.indexBar.setActive(loaded.firstOrNull()?.letter)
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
                if (!hasContactPermission()) permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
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
