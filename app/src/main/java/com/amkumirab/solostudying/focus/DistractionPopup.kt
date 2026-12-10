package com.amkumirab.solostudying.focus

import android.app.AlertDialog
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.provider.Settings
import android.view.Display
import android.view.Gravity
import android.view.WindowManager
import com.amkumirab.solostudying.R

/** One non-modal warning window owned by the monitoring service. */
internal class DistractionPopup(private val context: Context) {
    private var dialog: AlertDialog? = null
    private val windowContext by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
                ?.let {
                    context.createDisplayContext(it)
                        .createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
                }
        } else {
            context
        }
    }

    fun show(onReturn: () -> Unit, onStop: () -> Unit): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !Settings.canDrawOverlays(context)) return false
        dismiss()
        val popupContext = windowContext ?: return false
        val popup = AlertDialog.Builder(popupContext, R.style.Theme_SoloStudying_DistractionPopup)
            .setTitle(R.string.distraction_popup_title)
            .setMessage(R.string.distraction_popup_message)
            .setPositiveButton(R.string.distraction_popup_return) { _, _ -> onReturn() }
            .setNegativeButton(R.string.distraction_popup_stop) { _, _ -> onStop() }
            .setNeutralButton(R.string.distraction_popup_dismiss, null)
            .create()
        val window = popup.window ?: return false
        window.setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY)
        window.setGravity(Gravity.CENTER)
        window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL)
        popup.setCanceledOnTouchOutside(true)
        popup.setOnShowListener {
            popup.getButton(AlertDialog.BUTTON_POSITIVE).filterTouchesWhenObscured = true
            popup.getButton(AlertDialog.BUTTON_NEGATIVE).filterTouchesWhenObscured = true
        }
        popup.setOnDismissListener { if (dialog === popup) dialog = null }
        return try {
            popup.show()
            dialog = popup
            true
        } catch (_: WindowManager.BadTokenException) {
            // Permission may have been revoked since the last check.
            false
        } catch (_: WindowManager.InvalidDisplayException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    fun dismiss() {
        dialog?.dismiss()
        dialog = null
    }

    companion object {
        fun hasAccess(context: Context): Boolean =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && Settings.canDrawOverlays(context)
    }
}
