package com.cortexswarm.cortexkernel.demo.domain.usecases

import com.cortexswarm.cortexkernel.demo.data.repository.ChatRepository
import com.cortexswarm.cortexkernel.demo.domain.models.ToolCallTimelineEntry

class GetToolCallTimelineUseCase(private val repository: ChatRepository) {
    operator fun invoke(): List<ToolCallTimelineEntry> = repository.getToolCallTimeline()
}
