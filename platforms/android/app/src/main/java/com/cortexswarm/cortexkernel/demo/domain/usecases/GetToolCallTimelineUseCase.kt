package com.cortexswarm.cortexkernel.demo.domain.usecases

import com.cortexswarm.cortexkernel.demo.data.repository.ChatRepository
import com.cortexswarm.cortexkernel.planning.ToolCallRecord

class GetToolCallTimelineUseCase(private val repository: ChatRepository) {
    operator fun invoke(): List<ToolCallTimelineEntry> = repository.getToolCallTimeline()
}
