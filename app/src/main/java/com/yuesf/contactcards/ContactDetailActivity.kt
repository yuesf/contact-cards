package com.yuesf.contactcards

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.view.LayoutInflater
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.yuesf.contactcards.data.Contact
import com.yuesf.contactcards.data.ContactPhone
import com.yuesf.contactcards.data.ContactRepository
import com.yuesf.contactcards.databinding.ActivityDetailBinding
import com.yuesf.contactcards.databinding.ItemInfoCardBinding
import com.yuesf.contactcards.databinding.ItemPhoneCardBinding
import com.yuesf.contactcards.util.Avatars

class ContactDetailActivity : AppCompatActivity() {

    private lateinit var binding: ActivityDetailBinding
    private var contactId: Long = -1L
    private var contact: Contact? = null

    private val writePermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) toggleFavorite() else toast("没有写入通讯录权限，无法修改收藏")
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)

        contactId = intent.getLongExtra(EXTRA_ID, -1L)
        binding.btnBack.setOnClickListener { finish() }
        binding.btnQr.setOnClickListener { toast("分享名片二维码（示例未实现）") }
        binding.actionEdit.setOnClickListener { openSystemEditor() }
        binding.actionShare.setOnClickListener { shareContact() }
        binding.actionFavorite.setOnClickListener {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_CONTACTS) ==
                PackageManager.PERMISSION_GRANTED
            ) {
                toggleFavorite()
            } else {
                writePermissionLauncher.launch(Manifest.permission.WRITE_CONTACTS)
            }
        }

        loadContact()
    }

    private fun loadContact() {
        Thread {
            val loaded = ContactRepository.load(applicationContext, contactId)
            runOnUiThread {
                if (loaded == null) {
                    toast("联系人不存在")
                    finish()
                } else {
                    contact = loaded
                    bind(loaded)
                }
            }
        }.start()
    }

    private fun bind(item: Contact) {
        binding.tvName.text = item.name
        binding.tvBigAvatar.visibility = View.VISIBLE
        Avatars.bindText(binding.tvBigAvatar, this, item.name, 38f)
        if (!item.photoUri.isNullOrEmpty()) {
            Avatars.bindPhoto(binding.ivBigPhoto, this, item.photoUri)
            binding.tvBigAvatar.visibility = View.GONE
        } else {
            binding.ivBigPhoto.visibility = View.GONE
        }

        binding.cardContainer.removeAllViews()
        item.phones.forEach { addPhoneCard(it) }
        item.emails.forEach { addInfoCard(it.address, it.label) }
        if (item.phones.isEmpty() && item.emails.isEmpty()) {
            addInfoCard("暂无号码", "")
        }
        addInfoCard("默认", "电话铃声")

        updateFavoriteAction(item.starred)
    }

    private fun addPhoneCard(phone: ContactPhone) {
        val card = ItemPhoneCardBinding.inflate(LayoutInflater.from(this), binding.cardContainer, false)
        card.tvNumber.text = formatNumber(phone.number)
        card.tvType.text = phone.label
        card.btnCall.setOnClickListener { dial(phone.number) }
        card.btnSms.setOnClickListener { sms(phone.number) }
        card.root.setOnClickListener { dial(phone.number) }
        binding.cardContainer.addView(card.root)
    }

    private fun addInfoCard(title: String, subtitle: String) {
        val card = ItemInfoCardBinding.inflate(LayoutInflater.from(this), binding.cardContainer, false)
        card.tvTitle.text = title
        card.tvSubtitle.text = subtitle
        card.tvSubtitle.visibility = if (subtitle.isEmpty()) View.GONE else View.VISIBLE
        binding.cardContainer.addView(card.root)
    }

    private fun updateFavoriteAction(starred: Boolean) {
        binding.ivActionFavorite.setImageResource(
            if (starred) R.drawable.ic_star_filled else R.drawable.ic_star,
        )
        binding.ivActionFavorite.imageTintList = ContextCompat.getColorStateList(
            this,
            if (starred) R.color.accent else R.color.icon_dark,
        )
        binding.tvActionFavorite.text = if (starred) "已收藏" else getString(R.string.favorite)
    }

    private fun toggleFavorite() {
        val current = contact ?: return
        val target = !current.starred
        val ok = ContactRepository.setStarred(this, current.id, target)
        if (!ok) {
            toast("修改失败")
            return
        }
        contact = current.copy(starred = target)
        updateFavoriteAction(target)
        toast(if (target) "已加入收藏" else "已取消收藏")
    }

    private fun openSystemEditor() {
        val uri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId)
        val intent = Intent(Intent.ACTION_EDIT, uri)
        runCatching { startActivity(intent) }
            .onFailure { toast("没有可用的联系人编辑器") }
    }

    private fun shareContact() {
        val item = contact ?: return
        val text = buildString {
            append(item.name)
            item.phones.forEach { append("\n").append(it.number) }
            item.emails.forEach { append("\n").append(it.address) }
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        runCatching { startActivity(Intent.createChooser(intent, "分享联系人")) }
    }

    private fun dial(number: String) {
        startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(number)}")))
    }

    private fun sms(number: String) {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(number)}"))
        runCatching { startActivity(intent) }.onFailure { toast("没有可用的短信应用") }
    }

    /** 11 位手机号按 3-4-4 分组显示，和系统联系人一致。 */
    private fun formatNumber(raw: String): String {
        val digits = raw.replace(" ", "").replace("-", "")
        if (digits.length == 11 && digits.startsWith("1") && digits.all { it.isDigit() }) {
            return "${digits.substring(0, 3)} ${digits.substring(3, 7)} ${digits.substring(7)}"
        }
        return raw
    }

    private fun toast(text: String) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
    }

    companion object {
        private const val EXTRA_ID = "extra_contact_id"

        fun intent(context: Context, contactId: Long): Intent =
            Intent(context, ContactDetailActivity::class.java).putExtra(EXTRA_ID, contactId)
    }
}
