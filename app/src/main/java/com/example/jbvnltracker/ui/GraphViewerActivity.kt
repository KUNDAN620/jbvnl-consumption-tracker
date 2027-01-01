package com.example.jbvnltracker.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.os.Bundle
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.jbvnltracker.databinding.ActivityGraphViewerBinding
import com.example.jbvnltracker.util.GraphSnapshotManager
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class GraphViewerActivity : AppCompatActivity() {

    private lateinit var binding: ActivityGraphViewerBinding
    private val imgMatrix = Matrix()
    private var currentScale = 1f
    private var lastTouchX = 0f
    private var lastTouchY = 0f
    private var activeBitmap: Bitmap? = null

    private var snapshots: List<File> = emptyList()
    private var currentIndex = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityGraphViewerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.toolbar.setNavigationOnClickListener { finish() }

        snapshots = GraphSnapshotManager.getAllSnapshots(this)
        val requestedPath = intent.getStringExtra(EXTRA_GRAPH_PATH)
        if (!requestedPath.isNullOrBlank()) {
            val found = snapshots.indexOfFirst { it.absolutePath == requestedPath }
            if (found >= 0) currentIndex = found
        }

        if (snapshots.isEmpty()) {
            Toast.makeText(this, "No saved graph snapshots yet", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        setupTouchZoom()

        binding.btnPrevGraph.setOnClickListener {
            if (currentIndex + 1 < snapshots.size) {
                currentIndex++
                showCurrentSnapshot()
            }
        }
        binding.btnNextGraph.setOnClickListener {
            if (currentIndex > 0) {
                currentIndex--
                showCurrentSnapshot()
            }
        }
        binding.btnShareGraph.setOnClickListener {
            GraphSnapshotManager.shareSnapshot(this, snapshots[currentIndex])
        }

        binding.ivZoomGraph.post { showCurrentSnapshot() }
    }

    private fun showCurrentSnapshot() {
        val file = snapshots[currentIndex]
        val bmp = BitmapFactory.decodeFile(file.absolutePath) ?: return
        activeBitmap = bmp
        binding.ivZoomGraph.setImageBitmap(bmp)
        fitImageToView()

        val dateText = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US)
            .format(Date(file.lastModified()))
        binding.tvSnapshotInfo.text =
            "${file.name}  •  $dateText  (${currentIndex + 1}/${snapshots.size})  •  Pinch to zoom"

        binding.btnPrevGraph.isEnabled = currentIndex + 1 < snapshots.size
        binding.btnNextGraph.isEnabled = currentIndex > 0
    }

    private fun fitImageToView() {
        val bmp = activeBitmap ?: return
        val vw = binding.ivZoomGraph.width.toFloat()
        val vh = binding.ivZoomGraph.height.toFloat()
        if (vw <= 0f || vh <= 0f) return

        val scale = minOf(vw / bmp.width.toFloat(), vh / bmp.height.toFloat())
        val dx = (vw - bmp.width * scale) / 2f
        val dy = (vh - bmp.height * scale) / 2f

        imgMatrix.reset()
        imgMatrix.postScale(scale, scale)
        imgMatrix.postTranslate(dx, dy)
        currentScale = 1f
        binding.ivZoomGraph.imageMatrix = imgMatrix
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupTouchZoom() {
        val scaleDetector = ScaleGestureDetector(
            this,
            object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScale(detector: ScaleGestureDetector): Boolean {
                    val factor = detector.scaleFactor
                    val target = (currentScale * factor).coerceIn(0.8f, 5.0f)
                    val applied = target / currentScale
                    currentScale = target
                    imgMatrix.postScale(applied, applied, detector.focusX, detector.focusY)
                    binding.ivZoomGraph.imageMatrix = imgMatrix
                    return true
                }
            }
        )

        val gestureDetector = GestureDetector(
            this,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onDoubleTap(e: MotionEvent): Boolean {
                    fitImageToView()
                    return true
                }
            }
        )

        binding.ivZoomGraph.setOnTouchListener { _, event ->
            scaleDetector.onTouchEvent(event)
            gestureDetector.onTouchEvent(event)

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    lastTouchX = event.x
                    lastTouchY = event.y
                }

                MotionEvent.ACTION_MOVE -> {
                    if (!scaleDetector.isInProgress && event.pointerCount == 1) {
                        val dx = event.x - lastTouchX
                        val dy = event.y - lastTouchY
                        imgMatrix.postTranslate(dx, dy)
                        binding.ivZoomGraph.imageMatrix = imgMatrix
                        lastTouchX = event.x
                        lastTouchY = event.y
                    }
                }
            }
            true
        }
    }

    companion object {
        const val EXTRA_GRAPH_PATH = "extra_graph_path"
    }
}
