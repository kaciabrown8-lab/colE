package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AgentAccent(val label: String) {
  CYAN("Cyan"),
  AMBER("Amber"),
  EMERALD("Emerald"),
  VIOLET("Violet");

  companion object {
    fun fromRaw(raw: String?): AgentAccent =
      entries.firstOrNull { it.name == raw } ?: CYAN
  }
}

enum class MissionPriority(val label: String) {
  HIGH("High"),
  MEDIUM("Medium"),
  LOW("Low");

  companion object {
    fun fromRaw(raw: String?): MissionPriority =
      entries.firstOrNull { it.name == raw } ?: MEDIUM
  }
}

enum class MemoryCategory(val label: String) {
  PREFERENCE("Preference"),
  PROJECT("Project"),
  WORKFLOW("Workflow"),
  FACT("Fact");

  companion object {
    fun fromRaw(raw: String?): MemoryCategory =
      entries.firstOrNull { it.name == raw } ?: PROJECT
  }
}

enum class SkillCategory(val label: String) {
  CODING("Coding"),
  RESEARCH("Research"),
  PRODUCTIVITY("Productivity"),
  OPS("Ops");

  companion object {
    fun fromRaw(raw: String?): SkillCategory =
      entries.firstOrNull { it.name == raw } ?: PRODUCTIVITY
  }
}

enum class BriefingUrgency(val label: String) {
  FOCUS("Focus"),
  READY("Ready"),
  ALERT("Alert");

  companion object {
    fun fromRaw(raw: String?): BriefingUrgency =
      entries.firstOrNull { it.name == raw } ?: READY
  }
}

enum class BriefingDomain(val label: String) {
  CODING("Coding"),
  WRITING("Writing"),
  OPS("Ops"),
  DAILY("Daily");

  companion object {
    fun fromRaw(raw: String?): BriefingDomain =
      entries.firstOrNull { it.name == raw } ?: DAILY
  }
}

enum class BriefingFeedback(val label: String) {
  NONE("Pending"),
  ACCEPTED("Helpful"),
  REJECTED("Not helpful");

  companion object {
    fun fromRaw(raw: String?): BriefingFeedback =
      entries.firstOrNull { it.name == raw } ?: NONE
  }
}

@Keep
@IgnoreExtraProperties
data class AgentProfile(
  @DocumentId val id: String = "",
  val userId: String = "",
  val name: String = "",
  val role: String = "",
  val systemPrompt: String = "",
  val accent: String = AgentAccent.CYAN.name,
  val pinned: Boolean = false,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AgentSession(
  @DocumentId val id: String = "",
  val userId: String = "",
  val title: String = "",
  val agentId: String = "",
  val agentName: String = "",
  val lastPreview: String = "",
  val messageCount: Long = 0L,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AgentMessage(
  @DocumentId val id: String = "",
  val userId: String = "",
  val role: String = "USER",
  val content: String = "",
  val hasAttachment: Boolean = false,
  val modelUsed: String? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AgentMission(
  @DocumentId val id: String = "",
  val userId: String = "",
  val title: String = "",
  val summary: String = "",
  val priority: String = MissionPriority.MEDIUM.name,
  val done: Boolean = false,
  val steps: List<String> = emptyList(),
  val completedStepIndices: List<Long> = emptyList(),
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AgentMemory(
  @DocumentId val id: String = "",
  val userId: String = "",
  val title: String = "",
  val content: String = "",
  val category: String = MemoryCategory.PROJECT.name,
  val active: Boolean = true,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AgentSkill(
  @DocumentId val id: String = "",
  val userId: String = "",
  val name: String = "",
  val command: String = "/skill",
  val category: String = SkillCategory.PRODUCTIVITY.name,
  val description: String = "",
  val instructions: String = "",
  val enabled: Boolean = true,
  val usageCount: Long = 0L,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ProactiveBriefing(
  @DocumentId val id: String = "",
  val userId: String = "",
  val headline: String = "",
  val callout: String = "",
  val suggestedPrompt: String = "",
  val urgency: String = BriefingUrgency.READY.name,
  val sceneDomain: String = BriefingDomain.DAILY.name,
  val confidence: Long = 75L,
  val feedback: String = BriefingFeedback.NONE.name,
  val dismissed: Boolean = false,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)
