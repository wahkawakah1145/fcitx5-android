/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2025 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.ui.main

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import kotlin.math.abs
import android.graphics.Bitmap
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.SeekBar
import androidx.core.view.drawToBitmap
import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.viewpager2.widget.ViewPager2
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.graphics.drawable.DrawerArrowDrawable
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.fragment.NavHostFragment
import com.google.android.material.snackbar.Snackbar
import org.fcitx.fcitx5.android.BuildConfig
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.databinding.ActivityMainBinding
import org.fcitx.fcitx5.android.ui.main.settings.SettingsRoute
import org.fcitx.fcitx5.android.ui.main.settings.theme.AppUiThemeHelper
import org.fcitx.fcitx5.android.ui.setup.SetupActivity
import org.fcitx.fcitx5.android.utils.navigateWithAnim
import org.fcitx.fcitx5.android.utils.parcelable
import org.fcitx.fcitx5.android.utils.startActivity
import splitties.dimensions.dp
import splitties.views.topPadding

class MainActivity : AppCompatActivity() {

    private val viewModel: MainViewModel by viewModels()

    private lateinit var navController: NavController
    private lateinit var shareReceiveManager: ShareReceiveManager
    private var navHostContainer: View? = null
    private var previousSnapshotView: ImageView? = null
    private val backStackSnapshots = ArrayDeque<Bitmap>()
    private var lastDestinationId: Int = 0
    private var lastBackStackDepth: Int = 0

    private var swipeStartX = 0f
    private var swipeStartY = 0f
    private var swipeTracking = false
    private var swipeDragging = false

    override fun onCreate(savedInstanceState: Bundle?) {
        AppUiThemeHelper.applyToActivity(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val binding = ActivityMainBinding.inflate(layoutInflater)
        navHostContainer = binding.navHostFragment
        previousSnapshotView = binding.previousScreenSnapshot
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, windowInsets ->
            val statusBars = windowInsets.getInsets(WindowInsetsCompat.Type.statusBars())
            val navBars = windowInsets.getInsets(WindowInsetsCompat.Type.navigationBars())
            binding.root.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                leftMargin = navBars.left
                rightMargin = navBars.right
            }
            binding.toolbar.topPadding = statusBars.top
            windowInsets
        }
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        // always show toolbar back arrow icon
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        navController = binding.navHostFragment.getFragment<NavHostFragment>().navController
        navController.graph = SettingsRoute.createGraph(navController)
        shareReceiveManager = ShareReceiveManager(this) { message, action ->
            Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG).apply {
                action?.let { callback ->
                    setAction(R.string.edit) { callback() }
                }
            }.show()
        }
        binding.toolbar.setNavigationOnClickListener {
            // prevent navigate up when child fragment has enabled `OnBackPressedCallback`
            if (onBackPressedDispatcher.hasEnabledCallbacks()) {
                onBackPressedDispatcher.onBackPressed()
                return@setNavigationOnClickListener
            }
            // "minimize" the activity if we can't go back
            navController.navigateUp() || onSupportNavigateUp() || moveTaskToBack(false)
        }
        viewModel.toolbarTitle.observe(this) {
            supportActionBar!!.title = it
        }
        viewModel.toolbarShadow.observe(this) {
            binding.toolbar.elevation = dp(if (it) 4f else 0f)
        }
        val predictiveBackCallback = object : OnBackPressedCallback(false) {
            override fun handleOnBackStarted(backEvent: BackEventCompat) {
                showPreviousSnapshotUnderneath()
            }

            override fun handleOnBackProgressed(backEvent: BackEventCompat) {
                val container = navHostContainer ?: return
                val width = container.width.coerceAtLeast(1).toFloat()
                val progress = backEvent.progress.coerceIn(0f, 1f)
                val dir = if (backEvent.swipeEdge == BackEventCompat.EDGE_LEFT) 1f else -1f
                container.translationX = dir * progress * width * 0.85f
                previousSnapshotView?.translationX = -dir * width * 0.2f * (1f - progress)
            }

            override fun handleOnBackCancelled() {
                resetNavHostTransform(animate = true)
            }

            override fun handleOnBackPressed() {
                completeSwipeBackExit()
            }
        }
        onBackPressedDispatcher.addCallback(this, predictiveBackCallback)

        navController.addOnDestinationChangedListener { controller, dest, _ ->
            val currentDepth = controller.currentBackStack.value.size
            if (lastDestinationId != 0 && currentDepth > lastBackStackDepth) {
                captureCurrentScreenSnapshot()
            } else if (currentDepth < lastBackStackDepth && backStackSnapshots.isNotEmpty()) {
                backStackSnapshots.removeLast()
            }
            lastDestinationId = dest.id
            lastBackStackDepth = currentDepth
            dest.label?.let { viewModel.setToolbarTitle(it.toString()) }
            predictiveBackCallback.isEnabled = navController.previousBackStackEntry != null
            // Always guarantee navHostContainer is visible & reset after destination switches
            navHostContainer?.post {
                navHostContainer?.apply {
                    animate().cancel()
                    translationX = 0f
                    scaleX = 1f
                    scaleY = 1f
                    alpha = 1f
                }
                hidePreviousSnapshotUnderneath()
            }
            if (dest.hasRoute<SettingsRoute.Theme>()) {
                viewModel.disableToolbarShadow()
            } else {
                viewModel.enableToolbarShadow()
            }
        }
        processIntent(intent, savedInstanceState)
        checkNotificationPermission()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        processIntent(intent, null)
    }

    private fun captureCurrentScreenSnapshot() {
        val container = navHostContainer ?: return
        if (container.width <= 0 || container.height <= 0) return
        runCatching {
            val bmp = container.drawToBitmap()
            backStackSnapshots.addLast(bmp)
            while (backStackSnapshots.size > 6) {
                backStackSnapshots.removeFirst().recycle()
            }
        }
    }

    private fun showPreviousSnapshotUnderneath() {
        val snapView = previousSnapshotView ?: return
        val bmp = backStackSnapshots.lastOrNull()
        if (bmp != null && !bmp.isRecycled) {
            snapView.setImageBitmap(bmp)
            snapView.visibility = View.VISIBLE
            snapView.translationX = 0f
        }
    }

    private fun hidePreviousSnapshotUnderneath() {
        previousSnapshotView?.apply {
            animate().cancel()
            translationX = 0f
            visibility = View.GONE
            setImageDrawable(null)
        }
    }

    private fun completeSwipeBackExit() {
        val container = navHostContainer
        if (container == null || container.width <= 0) {
            hidePreviousSnapshotUnderneath()
            navController.navigateUp()
            return
        }
        val targetX = if (container.translationX < 0f) -container.width.toFloat() else container.width.toFloat()
        previousSnapshotView?.animate()?.translationX(0f)?.setDuration(120L)?.start()
        container.animate()
            .translationX(targetX)
            .setDuration(120L)
            .withEndAction {
                // Keep departing screen invisible while popping so it never flashes at x=0;
                // previousSnapshotView seamlessly holds the underlying previous screen until
                // the popped Fragment draws its first frame.
                container.alpha = 0f
                container.translationX = 0f
                navController.navigateUp()
                container.post {
                    container.alpha = 1f
                    hidePreviousSnapshotUnderneath()
                }
            }
            .start()
    }

    private fun resetNavHostTransform(animate: Boolean) {
        val container = navHostContainer ?: return
        if (animate) {
            previousSnapshotView?.animate()?.translationX(0f)?.setDuration(150L)?.start()
            container.animate()
                .translationX(0f)
                .setDuration(150L)
                .withEndAction { hidePreviousSnapshotUnderneath() }
                .start()
        } else {
            container.animate().cancel()
            container.translationX = 0f
            hidePreviousSnapshotUnderneath()
        }
    }

    private fun hasHorizontalScrollableUnderTouch(view: View?, rawX: Float, rawY: Float): Boolean {
        if (view == null || view.visibility != View.VISIBLE) return false
        val loc = IntArray(2)
        view.getLocationOnScreen(loc)
        val inBounds = rawX >= loc[0] && rawX <= loc[0] + view.width &&
            rawY >= loc[1] && rawY <= loc[1] + view.height
        if (!inBounds) return false
        if (view is SeekBar || view is HorizontalScrollView || view is ViewPager2 || view.canScrollHorizontally(-1)) {
            return true
        }
        if (view is ViewGroup) {
            for (i in view.childCount - 1 downTo 0) {
                if (hasHorizontalScrollableUnderTouch(view.getChildAt(i), rawX, rawY)) {
                    return true
                }
            }
        }
        return false
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (AppUiThemeHelper.swipeBackEnabled && ::navController.isInitialized) {
            val canGoBack = navController.previousBackStackEntry != null
            if (canGoBack) {
                val touchSlop = ViewConfiguration.get(this).scaledTouchSlop.toFloat()
                val container = navHostContainer
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        swipeStartX = ev.rawX
                        swipeStartY = ev.rawY
                        swipeTracking = container != null &&
                            !hasHorizontalScrollableUnderTouch(container, ev.rawX, ev.rawY)
                        swipeDragging = false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (swipeTracking && container != null) {
                            val dx = ev.rawX - swipeStartX
                            val dy = abs(ev.rawY - swipeStartY)
                            if (!swipeDragging) {
                                if (dy > touchSlop && dy > abs(dx)) {
                                    // Vertical scroll takes precedence
                                    swipeTracking = false
                                } else if (dx > touchSlop * 1.2f && dx > dy * 1.8f) {
                                    swipeDragging = true
                                    showPreviousSnapshotUnderneath()
                                    // Cancel child press/click state when horizontal swipe-back begins
                                    val cancelEv = MotionEvent.obtain(ev).apply {
                                        action = MotionEvent.ACTION_CANCEL
                                    }
                                    super.dispatchTouchEvent(cancelEv)
                                    cancelEv.recycle()
                                }
                            }
                            if (swipeDragging) {
                                val width = container.width.coerceAtLeast(1).toFloat()
                                val clampedDx = dx.coerceIn(0f, width)
                                val progress = clampedDx / width
                                container.translationX = clampedDx
                                previousSnapshotView?.translationX = -width * 0.2f * (1f - progress)
                                return true
                            }
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        if (swipeDragging && container != null) {
                            val dx = ev.rawX - swipeStartX
                            val triggerDistance = (container.width * 0.22f).coerceAtLeast(dp(72).toFloat())
                            val shouldPop = ev.actionMasked == MotionEvent.ACTION_UP && dx >= triggerDistance
                            swipeTracking = false
                            swipeDragging = false
                            if (shouldPop) {
                                completeSwipeBackExit()
                            } else {
                                resetNavHostTransform(animate = true)
                            }
                            return true
                        }
                        swipeTracking = false
                        swipeDragging = false
                    }
                }
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun onSupportNavigateUp(): Boolean {
        // prevent navigate up when child fragment has enabled `OnBackPressedCallback`
        if (onBackPressedDispatcher.hasEnabledCallbacks()) {
            onBackPressedDispatcher.onBackPressed()
            return true
        }
        // "minimize" the activity if we can't go back
        return navController.navigateUp() || super.onSupportNavigateUp() || moveTaskToBack(false)
    }

    private fun processIntent(intent: Intent?, savedInstanceState: Bundle? = null) {
        val action = intent?.action ?: return
        when (action) {
            Intent.ACTION_MAIN -> if (SetupActivity.shouldShowUp()) {
                startActivity<SetupActivity>()
            }
            Intent.ACTION_VIEW -> intent.data?.let {
                AlertDialog.Builder(this)
                    .setTitle(R.string.pinyin_dict)
                    .setMessage(R.string.whether_import_dict)
                    .setNegativeButton(android.R.string.cancel) { _, _ -> }
                    .setPositiveButton(android.R.string.ok) { _, _ ->
                        navController.popBackStack(SettingsRoute.Index, false)
                        navController.navigateWithAnim(SettingsRoute.PinyinDict(it))
                    }
                    .show()
            }
            Intent.ACTION_RUN -> {
                val route = intent.parcelable<SettingsRoute>(EXTRA_SETTINGS_ROUTE) ?: return
                navController.popBackStack(SettingsRoute.Index, false)
                navController.navigateWithAnim(route)
            }
            Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE -> {
                shareReceiveManager.handle(intent, savedInstanceState)
            }
        }
    }

    private var needNotifications by AppPrefs.getInstance().internal.needNotifications

    private fun checkNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
                needNotifications = true
                return
            }
            // do not ask again if user denied the request
            if (!needNotifications) return
            // always show a dialog to explain why we need notification permission,
            // regardless of `shouldShowRequestPermissionRationale(...)`
            AlertDialog.Builder(this)
                .setIconAttribute(android.R.attr.alertDialogIcon)
                .setTitle(R.string.notification_permission_title)
                .setMessage(R.string.notification_permission_message)
                .setNegativeButton(R.string.i_do_not_need_it) { _, _ ->
                    // do not ask again if user denied the request
                    needNotifications = false
                }
                .setPositiveButton(R.string.grant_permission) { _, _ ->
                    requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 0)
                }
                .show()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != 0) return
        // do not ask again if user denied the request
        needNotifications = grantResults.getOrNull(0) == PackageManager.PERMISSION_GRANTED
    }

    override fun onStop() {
        viewModel.fcitx.runIfReady {
            save()
        }
        super.onStop()
    }

    companion object {
        const val EXTRA_SETTINGS_ROUTE = "${BuildConfig.APPLICATION_ID}.EXTRA_SETTINGS_ROUTE"
    }

}
