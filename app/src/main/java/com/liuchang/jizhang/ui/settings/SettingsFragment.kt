package com.liuchang.jizhang.ui.settings

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.liuchang.jizhang.R
import com.liuchang.jizhang.data.export.CsvExporter
import com.liuchang.jizhang.repo
import kotlinx.coroutines.launch

class SettingsFragment : Fragment() {

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.fragment_settings, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        // 子页面（分类管理）打开时隐藏设置行，避免视图层级残留
        val settingsContent = view.findViewById<View>(R.id.settings_content)

        // 子页面在返回栈中时，系统返回键先回退子页面而不是退出 App
        val backCallback = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                childFragmentManager.popBackStack()
            }
        }
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, backCallback)

        view.findViewById<View>(R.id.row_categories).setOnClickListener {
            settingsContent.visibility = View.GONE
            childFragmentManager.beginTransaction()
                .replace(R.id.settings_container, CategoryManageFragment())
                .addToBackStack(null)
                .commit()
        }
        childFragmentManager.addOnBackStackChangedListener {
            backCallback.isEnabled = childFragmentManager.backStackEntryCount > 0
            if (childFragmentManager.backStackEntryCount == 0) {
                settingsContent.visibility = View.VISIBLE
            }
        }
        view.findViewById<View>(R.id.row_export).setOnClickListener { exportCsv() }
        view.findViewById<View>(R.id.row_about).setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.about)
                .setMessage(R.string.about_text)
                .setPositiveButton(R.string.confirm, null)
                .show()
        }
    }

    private fun exportCsv() {
        viewLifecycleOwner.lifecycleScope.launch {
            val rows = repo.getAllForExport()
            if (rows.isEmpty()) {
                Toast.makeText(requireContext(), R.string.no_records_to_export, Toast.LENGTH_SHORT).show()
                return@launch
            }
            val result = CsvExporter.export(requireContext(), rows)
            if (result != null) {
                Toast.makeText(
                    requireContext(),
                    getString(R.string.export_success, result),
                    Toast.LENGTH_LONG
                ).show()
            } else {
                Toast.makeText(requireContext(), R.string.export_failed, Toast.LENGTH_LONG).show()
            }
        }
    }
}
