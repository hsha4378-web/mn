package com.mn.ipcamviewer.ui

import android.app.Activity
import android.content.Context
import android.content.DialogInterface
import android.text.InputFilter
import android.text.InputType
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mn.ipcamviewer.R
import com.mn.ipcamviewer.ai.PlateList
import com.mn.ipcamviewer.ai.PlateLists
import com.mn.ipcamviewer.ai.Plates
import com.mn.ipcamviewer.alert.Alerts
import com.mn.ipcamviewer.security.AppLock
import com.mn.ipcamviewer.security.PinRules

/** A text box with the usual dialog padding. */
internal fun dialogInput(c: Context, input: EditText): FrameLayout {
    val pad = (20 * c.resources.displayMetrics.density).toInt()
    return FrameLayout(c).apply { setPadding(pad, pad / 2, pad, 0); addView(input) }
}

internal fun toast(c: Context, text: String) = Toast.makeText(c, text, Toast.LENGTH_LONG).show()

/** Phone notifications: which ones, and in which hours. */
object AlertsDialog {
    fun show(a: Activity, askPermission: () -> Unit, onSaved: () -> Unit = {}) {
        val items = arrayOf(a.getString(R.string.alert_people_opt), a.getString(R.string.alert_vehicles_opt), a.getString(R.string.alert_offline_opt))
        val checked = booleanArrayOf(Alerts.people(a), Alerts.vehicles(a), Alerts.offline(a))
        var from = Alerts.fromHour(a)
        var to = Alerts.toHour(a)
        val d = MaterialAlertDialogBuilder(a)
            .setTitle(R.string.alerts)
            .setMultiChoiceItems(items, checked) { _, i, on -> checked[i] = on }
            .setNeutralButton(hoursText(a, from, to), null)
            .setPositiveButton(R.string.save) { _, _ ->
                Alerts.save(a, checked[0], checked[1], checked[2], from, to)
                if (Alerts.anyOn(a)) {
                    if (!Alerts.canPost(a)) askPermission()
                    chooseBackground(a, onSaved)
                } else onSaved()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
        // the hours button opens a chooser and keeps this dialog open
        d.getButton(DialogInterface.BUTTON_NEUTRAL).setOnClickListener { b ->
            chooseHours(a) { f, t ->
                from = f; to = t
                (b as? android.widget.Button)?.text = hoursText(a, from, to)
            }
        }
    }

    /** cameras watched also when the app is closed (a picture every few seconds) */
    private fun chooseBackground(a: Activity, onSaved: () -> Unit) {
        val store = com.mn.ipcamviewer.data.CameraStore.get(a)
        val cams = store.cameras.toList()
        if (cams.isEmpty()) { onSaved(); return }
        val checked = BooleanArray(cams.size) { cams[it].monitor }
        MaterialAlertDialogBuilder(a)
            .setTitle(R.string.alerts_background)
            .setMultiChoiceItems(cams.map { it.name + if (it.aiEnabled) "" else "  (" + a.getString(R.string.alerts_status_only) + ")" }.toTypedArray(), checked) { _, i, on -> checked[i] = on }
            .setPositiveButton(R.string.save) { _, _ ->
                cams.forEachIndexed { i, c -> c.monitor = checked[i] }
                store.save()
                toast(a, a.getString(if (checked.any { it }) R.string.alerts_background_note else R.string.alerts_note))
                onSaved()
                if (checked.any { it }) batteryHint(a)
            }
            .setNegativeButton(R.string.alerts_foreground_only) { _, _ ->
                cams.forEach { it.monitor = false }
                store.save()
                toast(a, a.getString(R.string.alerts_note))
                onSaved()
            }
            .show()
    }

    /** background alerts stop when Android puts the app to sleep: point to the battery setting */
    fun batteryHint(a: Activity) {
        val pm = a.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
        if (pm.isIgnoringBatteryOptimizations(a.packageName)) return
        MaterialAlertDialogBuilder(a)
            .setTitle(R.string.battery_settings)
            .setMessage(R.string.alerts_battery_note)
            .setPositiveButton(R.string.battery_settings) { _, _ ->
                runCatching { a.startActivity(android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                    .onFailure { runCatching { a.startActivity(android.content.Intent(android.provider.Settings.ACTION_SETTINGS)) } }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun hour(h: Int) = "%02d:00".format(h)

    private fun hoursText(c: Context, from: Int, to: Int) =
        if (from < 0 || from == to) c.getString(R.string.alert_hours_all) else c.getString(R.string.alert_hours_range, hour(from), hour(to))

    private fun chooseHours(a: Activity, done: (Int, Int) -> Unit) {
        val options = arrayOf(a.getString(R.string.hours_all_day), a.getString(R.string.hours_night), a.getString(R.string.hours_custom))
        MaterialAlertDialogBuilder(a).setItems(options) { _, i ->
            when (i) {
                0 -> done(-1, -1)
                1 -> done(20, 6)
                else -> pickHour(a, R.string.hours_from) { f -> pickHour(a, R.string.hours_to) { t -> done(f, t) } }
            }
        }.show()
    }

    private fun pickHour(a: Activity, title: Int, done: (Int) -> Unit) {
        MaterialAlertDialogBuilder(a).setTitle(title)
            .setItems((0..23).map { hour(it) }.toTypedArray()) { _, i -> done(i) }
            .show()
    }
}

/** Black and white lists of plate numbers. */
object PlateListsDialog {
    fun show(a: Activity) {
        val lists = PlateLists.get(a)
        val names = arrayOf(
            a.getString(R.string.black_list) + " (" + lists.get(PlateList.BLACK).size + ")",
            a.getString(R.string.white_list) + " (" + lists.get(PlateList.WHITE).size + ")",
        )
        MaterialAlertDialogBuilder(a).setTitle(R.string.plate_lists)
            .setItems(names) { _, i -> showList(a, if (i == 0) PlateList.BLACK else PlateList.WHITE) }
            .show()
    }

    private fun title(a: Activity, list: PlateList) = a.getString(if (list == PlateList.BLACK) R.string.black_list else R.string.white_list)

    fun showList(a: Activity, list: PlateList) {
        val plates = PlateLists.get(a).get(list)
        val b = MaterialAlertDialogBuilder(a).setTitle(title(a, list))
        if (plates.isEmpty()) b.setMessage(a.getString(R.string.list_empty) + "\n\n" + help(a, list))
        else b.setItems(plates.map { EventsActivity.ltr(it) }.toTypedArray()) { _, i -> confirmRemove(a, list, plates[i]) }
        b.setPositiveButton(R.string.add_plate) { _, _ -> addPlate(a, list) }
            .setNegativeButton(android.R.string.ok, null)
            .show()
    }

    private fun help(a: Activity, list: PlateList) =
        a.getString(if (list == PlateList.BLACK) R.string.black_list_help else R.string.white_list_help)

    private fun confirmRemove(a: Activity, list: PlateList, plate: String) {
        MaterialAlertDialogBuilder(a)
            .setMessage(EventsActivity.report(a, plate, com.mn.ipcamviewer.ai.AiEventStore.get(a).all()) + "\n\n" +
                a.getString(R.string.remove_plate, EventsActivity.ltr(plate)))
            .setPositiveButton(R.string.remove) { _, _ -> PlateLists.get(a).remove(list, plate); showList(a, list) }
            .setNegativeButton(R.string.cancel) { _, _ -> showList(a, list) }
            .show()
    }

    fun addPlate(a: Activity, list: PlateList, preset: String = "") {
        val input = EditText(a).apply {
            hint = a.getString(R.string.plate_number)
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
            textDirection = android.view.View.TEXT_DIRECTION_LTR
            setText(preset)
        }
        MaterialAlertDialogBuilder(a).setTitle(title(a, list))
            .setMessage(help(a, list))
            .setView(dialogInput(a, input))
            .setPositiveButton(R.string.save) { _, _ ->
                val p = Plates.normalize(input.text.toString())
                if (p.isNotEmpty()) PlateLists.get(a).add(list, p)
                showList(a, list)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /** from a detection: put its plate on the black or the white list */
    fun addFromEvent(a: Activity, plate: String) {
        MaterialAlertDialogBuilder(a).setTitle(EventsActivity.ltr(plate))
            .setItems(arrayOf(a.getString(R.string.black_list), a.getString(R.string.white_list))) { _, i ->
                PlateLists.get(a).add(if (i == 0) PlateList.BLACK else PlateList.WHITE, plate)
                toast(a, a.getString(R.string.added_to_list))
            }
            .show()
    }
}

/** Turn the PIN lock on, change it, or turn it off. */
object PinDialog {
    fun show(a: Activity) {
        if (!AppLock.isSet(a)) {
            MaterialAlertDialogBuilder(a).setTitle(R.string.pin_lock)
                .setMessage(R.string.pin_forget_warning)
                .setPositiveButton(R.string.continue_) { _, _ -> newPin(a, R.string.pin_on) }
                .setNegativeButton(R.string.cancel, null)
                .show()
            return
        }
        val fp = AppLock.useFingerprint(a)
        val items = arrayOf(
            a.getString(R.string.pin_change),
            a.getString(R.string.pin_fingerprint) + if (fp) " ✓" else "",
            a.getString(R.string.pin_turn_off),
        )
        MaterialAlertDialogBuilder(a).setTitle(R.string.pin_lock)
            .setItems(items) { _, i ->
                askPin(a, R.string.pin_current) { pin ->
                    if (!AppLock.check(a, pin)) { wrong(a); return@askPin }
                    when (i) {
                        0 -> newPin(a, R.string.pin_changed)
                        1 -> AppLock.setUseFingerprint(a, !fp)
                        else -> { AppLock.clear(a); toast(a, a.getString(R.string.pin_off)) }
                    }
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun wrong(a: Activity) {
        val left = AppLock.waitLeft(a)
        toast(a, if (left > 0) a.getString(R.string.pin_wait, left) else a.getString(R.string.wrong_pin))
    }

    private fun newPin(a: Activity, doneText: Int) {
        askPin(a, R.string.pin_new) { first ->
            if (!PinRules.valid(first)) { toast(a, a.getString(R.string.pin_invalid)); return@askPin }
            askPin(a, R.string.pin_again) { second ->
                if (first != second) { toast(a, a.getString(R.string.pin_mismatch)); return@askPin }
                AppLock.set(a, first)
                AppLock.unlocked = true
                toast(a, a.getString(doneText))
            }
        }
    }

    private fun askPin(a: Activity, title: Int, done: (String) -> Unit) {
        val input = EditText(a).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            filters = arrayOf(InputFilter.LengthFilter(PinRules.MAX))
            isSingleLine = true
        }
        val d: AlertDialog = MaterialAlertDialogBuilder(a).setTitle(title)
            .setView(dialogInput(a, input))
            .setPositiveButton(android.R.string.ok) { _, _ -> done(input.text.toString()) }
            .setNegativeButton(R.string.cancel, null)
            .show()
        input.requestFocus()
        d.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
    }
}
