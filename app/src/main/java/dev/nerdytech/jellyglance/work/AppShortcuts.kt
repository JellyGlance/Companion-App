package dev.nerdytech.jellyglance.work

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import dev.nerdytech.jellyglance.MainActivity
import dev.nerdytech.jellyglance.R

/** The "Approve all N" launcher shortcut, there only while an admin has requests waiting. */
object AppShortcuts {
    private const val APPROVE_ALL = "approve_all"

    fun update(context: Context, pending: Int?) {
        runCatching {
            if (pending == null || pending < 1) {
                ShortcutManagerCompat.removeDynamicShortcuts(context, listOf(APPROVE_ALL))
                return
            }
            val label = context.plural(R.plurals.shortcut_approve_all, pending)
            ShortcutManagerCompat.pushDynamicShortcut(
                context,
                ShortcutInfoCompat.Builder(context, APPROVE_ALL)
                    .setShortLabel(label).setLongLabel(context.plural(R.plurals.shortcut_approve_all_long, pending))
                    .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_approve))
                    .setIntent(
                        Intent(context, MainActivity::class.java).setAction(Intent.ACTION_VIEW)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            .putExtra(MainActivity.EXTRA_TAB, APPROVE_ALL),
                    )
                    .build(),
            )
        }
    }
}
