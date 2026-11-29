package com.kimaita.monies.ui.components

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kimaita.monies.data.SettingsRepository
import com.kimaita.monies.data.TransactionsRepository
import com.kimaita.monies.data.database.models.Category
import com.kimaita.monies.models.CategoryApplyMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class TransactionSheetViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val transactionsRepository: TransactionsRepository,
) : ViewModel() {

    val categories: StateFlow<List<Category>> = transactionsRepository.getCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val mode: StateFlow<CategoryApplyMode> = settingsRepository.categoryApplyMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CategoryApplyMode.ASK)

    /** The one-time tip over "Trace since this", until it is dismissed or the button is used. */
    val showTraceTip: StateFlow<Boolean> = settingsRepository.tipShown(SettingsRepository.TIP_TRACE_KEY)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun dismissTraceTip() {
        viewModelScope.launch { settingsRepository.dismissTip(SettingsRepository.TIP_TRACE_KEY) }
    }

    /** Sets the category; with [remember], [allFromSubject] becomes the answer from now on, so the question stops. */
    fun setCategory(transactionId: Long, subjectId: Long?, categoryId: Int, allFromSubject: Boolean, remember: Boolean = false) {
        viewModelScope.launch {
            if (remember) {
                settingsRepository.setCategoryApplyMode(if (allFromSubject) CategoryApplyMode.ALL else CategoryApplyMode.ONE)
            }
            transactionsRepository.assignCategory(transactionId, subjectId, categoryId, allFromSubject)
        }
    }
}
