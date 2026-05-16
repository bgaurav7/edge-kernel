package com.cortexswarm.cortexkernel.demo.ui.notifications

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.cortexswarm.cortexkernel.demo.ChatViewModel
import com.cortexswarm.cortexkernel.demo.R
import com.cortexswarm.cortexkernel.demo.databinding.FragmentNotificationsBinding
import com.cortexswarm.cortexkernel.history.AuthorRole

class NotificationsFragment : Fragment() {

    private var _binding: FragmentNotificationsBinding? = null
    private val binding get() = _binding!!

    private val chatViewModel: ChatViewModel by activityViewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentNotificationsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.textModelId.text = getString(R.string.info_model_id, chatViewModel.modelId)
        chatViewModel.messages.observe(viewLifecycleOwner) { messages ->
            val turns = messages.count { it.role == AuthorRole.Assistant }
            binding.textTurnCount.text = getString(R.string.info_turns, turns)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}