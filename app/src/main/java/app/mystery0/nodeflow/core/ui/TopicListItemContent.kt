package app.mystery0.nodeflow.core.ui

import app.mystery0.nodeflow.core.model.Topic

data class TopicNodeChip(
    val label: String,
    val nodeName: String,
)

fun topicNodeChip(topic: Topic): TopicNodeChip? = topicNodeChip(topic.node.name, topic.node.title)

internal fun topicNodeChip(name: String, title: String): TopicNodeChip? {
    val nodeName = name.trim()
    if (nodeName.isBlank()) return null
    return TopicNodeChip(
        label = title.ifBlank { nodeName },
        nodeName = nodeName,
    )
}

fun topicVotesChip(topic: Topic): String? {
    if (topic.votes <= 0) return null
    return "▲ ${topic.votes}"
}
