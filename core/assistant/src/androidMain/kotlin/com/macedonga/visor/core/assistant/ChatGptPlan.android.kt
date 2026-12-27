package com.macedonga.visor.core.assistant

import android.content.Context

fun ChatGptPlan(context: Context, store: AssistantConfigStore): ChatGptPlan {
    val prefs = context.getSharedPreferences("chatgpt_plan", Context.MODE_PRIVATE)
    LegacyChatGptMigration.run(context, prefs, store)
    return ChatGptPlan(prefs, store)
}
