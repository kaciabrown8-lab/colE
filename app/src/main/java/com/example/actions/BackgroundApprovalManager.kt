package com.example.actions

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.LocalWorkspaceStore
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

enum class ApprovalStatus {
  PENDING,
  APPROVED,
  DENIED,
}

data class PendingApprovalRequest(
  val id: String = "apr_${UUID.randomUUID().toString().take(8)}",
  val title: String,
  val detail: String,
  val source: String = "Cole Background",
  val actionType: PlannedActionType,
  val actionTitle: String = "",
  val actionBody: String = "",
  val listName: String = "",
  val items: List<String> = emptyList(),
  val hour: Int = -1,
  val minute: Int = 0,
  val durationSeconds: Int = 0,
  val startOffsetMinutes: Int = 60,
  val createdAtMs: Long = System.currentTimeMillis(),
  val status: ApprovalStatus = ApprovalStatus.PENDING,
)

/**
 * Local-first approval queue synced via a reactive StateFlow between the Compose UI
 * and Android notification BroadcastReceiver actions.
 */
object PendingApprovalStore {
  private const val PREFS_NAME = "relay_background_approvals_v1"
  private const val KEY_ITEMS = "approval_requests"
  private const val MAX_HISTORY = 25

  private val lock = Any()
  private var loaded = false
  private val _requests = MutableStateFlow<List<PendingApprovalRequest>>(emptyList())
  val requests: StateFlow<List<PendingApprovalRequest>> = _requests.asStateFlow()

  fun ensureLoaded(context: Context) {
    synchronized(lock) {
      if (loaded) return
      _requests.value = readFromPrefs(context)
      loaded = true
    }
  }

  fun reload(context: Context): List<PendingApprovalRequest> {
    synchronized(lock) {
      val list = readFromPrefs(context)
      _requests.value = list
      loaded = true
      return list
    }
  }

  fun add(context: Context, request: PendingApprovalRequest): PendingApprovalRequest {
    synchronized(lock) {
      if (!loaded) _requests.value = readFromPrefs(context)
      loaded = true
      val next = (listOf(request) + _requests.value.filterNot { it.id == request.id }).take(MAX_HISTORY)
      _requests.value = next
      writeToPrefs(context, next)
      return request
    }
  }

  fun updateStatus(context: Context, id: String, status: ApprovalStatus): PendingApprovalRequest? {
    synchronized(lock) {
      if (!loaded) _requests.value = readFromPrefs(context)
      loaded = true
      var matched: PendingApprovalRequest? = null
      val next =
        _requests.value.map { item ->
          if (item.id == id) {
            item.copy(status = status).also { matched = it }
          } else {
            item
          }
        }
      if (matched != null) {
        _requests.value = next
        writeToPrefs(context, next)
      }
      return matched
    }
  }

  fun clearResolved(context: Context) {
    synchronized(lock) {
      if (!loaded) _requests.value = readFromPrefs(context)
      loaded = true
      val next = _requests.value.filter { it.status == ApprovalStatus.PENDING }
      _requests.value = next
      writeToPrefs(context, next)
    }
  }

  fun getById(context: Context, id: String): PendingApprovalRequest? {
    ensureLoaded(context)
    return _requests.value.firstOrNull { it.id == id }
  }

  private fun readFromPrefs(context: Context): List<PendingApprovalRequest> {
    val raw =
      context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getString(KEY_ITEMS, "[]")
        ?: "[]"
    return runCatching {
      val arr = JSONArray(raw)
      (0 until arr.length()).mapNotNull { i ->
        val o = arr.optJSONObject(i) ?: return@mapNotNull null
        val type =
          PlannedActionType.entries.firstOrNull { it.name == o.optString("actionType") }
            ?: return@mapNotNull null
        val status =
          ApprovalStatus.entries.firstOrNull { it.name == o.optString("status") }
            ?: ApprovalStatus.PENDING
        val itemsArr = o.optJSONArray("items") ?: JSONArray()
        PendingApprovalRequest(
          id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
          title = o.optString("title"),
          detail = o.optString("detail"),
          source = o.optString("source", "Cole Background"),
          actionType = type,
          actionTitle = o.optString("actionTitle"),
          actionBody = o.optString("actionBody"),
          listName = o.optString("listName"),
          items = (0 until itemsArr.length()).map { itemsArr.getString(it) },
          hour = o.optInt("hour", -1),
          minute = o.optInt("minute", 0),
          durationSeconds = o.optInt("durationSeconds", 0),
          startOffsetMinutes = o.optInt("startOffsetMinutes", 60),
          createdAtMs = o.optLong("createdAtMs", System.currentTimeMillis()),
          status = status,
        )
      }
    }.getOrDefault(emptyList())
  }

  private fun writeToPrefs(context: Context, list: List<PendingApprovalRequest>) {
    val arr = JSONArray()
    list.forEach { item ->
      arr.put(
        JSONObject().apply {
          put("id", item.id)
          put("title", item.title)
          put("detail", item.detail)
          put("source", item.source)
          put("actionType", item.actionType.name)
          put("actionTitle", item.actionTitle)
          put("actionBody", item.actionBody)
          put("listName", item.listName)
          put("items", JSONArray(item.items))
          put("hour", item.hour)
          put("minute", item.minute)
          put("durationSeconds", item.durationSeconds)
          put("startOffsetMinutes", item.startOffsetMinutes)
          put("createdAtMs", item.createdAtMs)
          put("status", item.status.name)
        }
      )
    }
    context.applicationContext
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_ITEMS, arr.toString())
      .apply()
  }
}

object BackgroundApprovalManager {
  const val ACTION_APPROVE = "com.example.actions.BACKGROUND_APPROVE"
  const val ACTION_DENY = "com.example.actions.BACKGROUND_DENY"
  const val EXTRA_REQUEST_ID = "extra_approval_request_id"

  private const val CHANNEL_ID = "cole_background_approval_channel"
  private const val CHANNEL_NAME = "Background Action Approvals"
  private const val BASE_NOTIF_ID = 6200

  fun notificationIdFor(requestId: String): Int =
    BASE_NOTIF_ID + ((requestId.hashCode() and 0x7fffffff) % 800)

  fun ensureChannel(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      if (nm.getNotificationChannel(CHANNEL_ID) == null) {
        nm.createNotificationChannel(
          NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Approve or deny actions Cole requests while running in the background."
          }
        )
      }
    }
  }

  private fun hasNotifPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED

  fun enqueueAndNotify(context: Context, request: PendingApprovalRequest): PendingApprovalRequest {
    val saved = PendingApprovalStore.add(context, request.copy(status = ApprovalStatus.PENDING))
    postApprovalNotification(context, saved)
    return saved
  }

  fun postApprovalNotification(context: Context, request: PendingApprovalRequest) {
    if (!hasNotifPermission(context)) return
    ensureChannel(context)
    val notifId = notificationIdFor(request.id)

    val openApp =
      PendingIntent.getActivity(
        context,
        notifId,
        Intent(context, MainActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val approveIntent =
      PendingIntent.getBroadcast(
        context,
        notifId + 1000,
        Intent(context, BackgroundApprovalReceiver::class.java).apply {
          action = ACTION_APPROVE
          putExtra(EXTRA_REQUEST_ID, request.id)
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val denyIntent =
      PendingIntent.getBroadcast(
        context,
        notifId + 2000,
        Intent(context, BackgroundApprovalReceiver::class.java).apply {
          action = ACTION_DENY
          putExtra(EXTRA_REQUEST_ID, request.id)
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val notif =
      NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle("${request.source}: ${request.title}")
        .setContentText(request.detail)
        .setStyle(NotificationCompat.BigTextStyle().bigText(request.detail))
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
        .setAutoCancel(false)
        .setContentIntent(openApp)
        .addAction(0, "Approve", approveIntent)
        .addAction(0, "Deny", denyIntent)
        .build()

    NotificationManagerCompat.from(context).notify(notifId, notif)
  }

  fun approve(context: Context, requestId: String, postResultNotif: Boolean = true): ExecutedActionResult {
    val existing = PendingApprovalStore.getById(context, requestId)
      ?: return ExecutedActionResult("Approval", "Request not found.", false)
    if (existing.status != ApprovalStatus.PENDING) {
      NotificationManagerCompat.from(context).cancel(notificationIdFor(requestId))
      return ExecutedActionResult("Approval", "Already ${existing.status.name.lowercase()}.", false)
    }

    PendingApprovalStore.updateStatus(context, requestId, ApprovalStatus.APPROVED)
    NotificationManagerCompat.from(context).cancel(notificationIdFor(requestId))

    val result = executeApprovedRequest(context, existing)
    if (postResultNotif && hasNotifPermission(context)) {
      ensureChannel(context)
      val doneNotif =
        NotificationCompat.Builder(context, CHANNEL_ID)
          .setSmallIcon(R.mipmap.ic_launcher)
          .setContentTitle("Approved • ${existing.title}")
          .setContentText(result.detail)
          .setPriority(NotificationCompat.PRIORITY_DEFAULT)
          .setAutoCancel(true)
          .build()
      NotificationManagerCompat.from(context).notify(notificationIdFor(requestId) + 3000, doneNotif)
    }
    return result
  }

  fun deny(context: Context, requestId: String): Boolean {
    val updated = PendingApprovalStore.updateStatus(context, requestId, ApprovalStatus.DENIED)
    NotificationManagerCompat.from(context).cancel(notificationIdFor(requestId))
    return updated != null
  }

  fun sendTestApproval(context: Context): PendingApprovalRequest {
    val sample =
      PendingApprovalRequest(
        title = "Set 7:30 AM Alarm",
        detail = "Cole wants to open Clock and set a morning alarm for 7:30 AM. Tap Approve or Deny right from this notification.",
        source = "Hey Cole • Test",
        actionType = PlannedActionType.SET_ALARM,
        actionTitle = "Morning Alarm",
        hour = 7,
        minute = 30,
      )
    return enqueueAndNotify(context, sample)
  }

  fun executeApprovedRequest(context: Context, req: PendingApprovalRequest): ExecutedActionResult {
    return when (req.actionType) {
      PlannedActionType.SET_ALARM ->
        DeviceActionExecutor.launchAlarm(
          context,
          if (req.hour in 0..23) req.hour else 7,
          req.minute.coerceIn(0, 59),
          req.actionTitle.ifBlank { req.title },
        )
      PlannedActionType.SET_TIMER ->
        DeviceActionExecutor.launchTimer(
          context,
          req.durationSeconds.takeIf { it > 0 } ?: 300,
          req.actionTitle.ifBlank { req.title },
        )
      PlannedActionType.ADD_CALENDAR_EVENT ->
        DeviceActionExecutor.launchCalendarEvent(
          context,
          req.actionTitle.ifBlank { req.title },
          req.actionBody.ifBlank { req.detail },
          req.startOffsetMinutes,
        )
      PlannedActionType.SMART_HOME_HANDOFF -> {
        val opened = DeviceActionExecutor.openGoogleHomeApp(context)
        ExecutedActionResult(
          label = "Google Home",
          detail = if (opened) "Opened Google Home to complete \"${req.title}\"." else "Install Google Home to run \"${req.title}\".",
          succeeded = opened,
          canOpenGoogleHome = !opened,
        )
      }
      PlannedActionType.CREATE_NOTE, PlannedActionType.UPDATE_NOTE -> {
        val saved = LocalWorkspaceStore(context).upsertNote(null, req.actionTitle.ifBlank { req.title }, req.actionBody.ifBlank { req.detail })
        ExecutedActionResult("Note saved • ${saved.title}", saved.body.take(80), true)
      }
      PlannedActionType.ADD_LIST_ITEM -> {
        val targetItems = req.items.ifEmpty { listOf(req.actionTitle.ifBlank { req.title }) }
        val saved = LocalWorkspaceStore(context).addItemsToList(req.listName.ifBlank { "My List" }, targetItems)
        ExecutedActionResult("List • ${saved.name}", "Added ${targetItems.joinToString(", ")}", true)
      }
      PlannedActionType.CHECK_LIST_ITEM -> {
        val query = req.items.firstOrNull() ?: req.actionTitle.ifBlank { req.title }
        val ok = LocalWorkspaceStore(context).checkListItemByName(req.listName, query, true)
        ExecutedActionResult(if (ok) "Checked off • $query" else "Item not found • $query", if (ok) "Updated list" else "Check Notes & Lists", ok)
      }
      PlannedActionType.CREATE_GOAL -> {
        LocalWorkspaceStore(context).createMission(
          userId = "local_device",
          title = req.actionTitle.ifBlank { req.title },
          summary = req.actionBody.ifBlank { req.detail },
          priority = com.example.data.MissionPriority.MEDIUM,
          steps = req.items.ifEmpty { listOf("Outline plan", "Execute core step", "Review outcome") },
        )
        ExecutedActionResult("Goal saved", req.actionTitle.ifBlank { req.title }, true)
      }
      PlannedActionType.CAMERA_CHECK -> {
        val opened = DeviceActionExecutor.openGoogleHomeApp(context)
        ExecutedActionResult(
          label = "Camera check",
          detail = if (opened) "Opened Google Home cameras." else "Attach a camera snapshot in Cole to inspect.",
          succeeded = opened,
          canOpenGoogleHome = !opened,
          needsPhotoAttach = !opened,
        )
      }
    }
  }
}

class BackgroundApprovalReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent?) {
    val action = intent?.action ?: return
    val requestId = intent.getStringExtra(BackgroundApprovalManager.EXTRA_REQUEST_ID)?.trim().orEmpty()
    if (requestId.isEmpty()) return

    when (action) {
      BackgroundApprovalManager.ACTION_APPROVE -> {
        BackgroundApprovalManager.approve(context, requestId, postResultNotif = true)
      }
      BackgroundApprovalManager.ACTION_DENY -> {
        BackgroundApprovalManager.deny(context, requestId)
      }
    }
  }
}
