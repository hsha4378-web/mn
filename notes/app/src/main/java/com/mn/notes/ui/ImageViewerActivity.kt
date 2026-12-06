package com.mn.notes.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.mn.notes.R
import com.mn.notes.data.Images
import com.mn.notes.databinding.ActivityViewerBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ImageViewerActivity : AppCompatActivity() {
    companion object {
        const val EXTRA_NAMES = "names"
        const val EXTRA_POS = "pos"
        const val EXTRA_REMOVED = "removed"
    }

    private lateinit var b: ActivityViewerBinding
    private val names = ArrayList<String>()
    private val removed = ArrayList<String>()
    private val adapter = PageAdapter()
    private val storagePermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) saveCurrent()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityViewerBinding.inflate(layoutInflater)
        setContentView(b.root)
        edgeToEdge(b.root)
        names += intent.getStringArrayListExtra(EXTRA_NAMES) ?: arrayListOf()
        savedInstanceState?.getStringArrayList(EXTRA_REMOVED)?.let { r -> removed += r; names.removeAll(r.toSet()) }
        if (names.isEmpty()) { finish(); return }
        b.pager.adapter = adapter
        b.pager.setCurrentItem(intent.getIntExtra(EXTRA_POS, 0).coerceIn(0, names.size - 1), false)
        b.pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) { updateTitle() }
        })
        b.toolbar.setNavigationOnClickListener { finish() }
        b.toolbar.inflateMenu(R.menu.viewer)
        b.toolbar.setOnMenuItemClickListener {
            when (it.itemId) {
                R.id.share -> current()?.let { n ->
                    startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/*")
                        .putExtra(Intent.EXTRA_STREAM, Images.uri(this, n))
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), getString(R.string.share)))
                }
                R.id.save -> {
                    if (Build.VERSION.SDK_INT < 29 && ContextCompat.checkSelfPermission(this,
                            Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED)
                        storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    else saveCurrent()
                }
                R.id.delete -> Dialogs.confirm(this, R.string.image_delete_confirm, R.string.delete) { removeCurrent() }
            }
            true
        }
        updateTitle()
        publish()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putStringArrayList(EXTRA_REMOVED, removed)
    }

    private fun current() = names.getOrNull(b.pager.currentItem)

    private fun updateTitle() {
        b.toolbar.title = if (names.size > 1) "${b.pager.currentItem + 1} / ${names.size}" else ""
    }

    private fun publish() = setResult(RESULT_OK, Intent().putStringArrayListExtra(EXTRA_REMOVED, removed))

    private fun saveCurrent() {
        val n = current() ?: return
        lifecycleScope.launch {
            val ok = withContext(Dispatchers.IO) { Images.saveToGallery(applicationContext, n) }
            toast(if (ok) R.string.saved_to_gallery else R.string.failed)
        }
    }

    private fun removeCurrent() {
        val i = b.pager.currentItem
        val n = names.getOrNull(i) ?: return
        names.removeAt(i)
        removed += n
        adapter.notifyItemRemoved(i)
        publish()
        if (names.isEmpty()) finish() else updateTitle()
    }

    private fun toggleBars() {
        b.toolbar.visibility = if (b.toolbar.visibility == View.VISIBLE) View.GONE else View.VISIBLE
    }

    inner class PageAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount() = names.size
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val v = ZoomImageView(parent.context).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                setOnClickListener { toggleBars() }
            }
            return object : RecyclerView.ViewHolder(v) {}
        }
        override fun onBindViewHolder(h: RecyclerView.ViewHolder, position: Int) {
            val iv = h.itemView as ZoomImageView
            val max = maxOf(resources.displayMetrics.widthPixels, resources.displayMetrics.heightPixels) * 2
            Images.bind(lifecycleScope, iv, names[position], max.coerceAtMost(2560))
        }
    }
}
