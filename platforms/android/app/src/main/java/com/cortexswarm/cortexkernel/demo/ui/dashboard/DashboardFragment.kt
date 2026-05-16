package com.cortexswarm.cortexkernel.demo.ui.dashboard

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.cortexswarm.cortexkernel.demo.ChatViewModel
import com.cortexswarm.cortexkernel.demo.R
import com.cortexswarm.cortexkernel.demo.databinding.FragmentDashboardBinding

class DashboardFragment : Fragment() {

    private var _binding: FragmentDashboardBinding? = null
    private val binding get() = _binding!!

    private val chatViewModel: ChatViewModel by activityViewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentDashboardBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.editInstructions.setText(chatViewModel.instructions)
        binding.btnApply.setOnClickListener {
            val text = binding.editInstructions.text?.toString() ?: ""
            chatViewModel.applyInstructions(text)
            binding.textStatus.text = getString(R.string.instructions_applied)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}