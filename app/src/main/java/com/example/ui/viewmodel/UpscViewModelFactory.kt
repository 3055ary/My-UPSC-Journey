package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.UpscApplication
import com.example.data.repository.AppRepository

class UpscViewModelFactory(
    private val app: UpscApplication
) : ViewModelProvider.Factory {
    private val repository: AppRepository get() = app.repository

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(HomeAndSyllabusViewModel::class.java) ->
                HomeAndSyllabusViewModel(repository) as T
            modelClass.isAssignableFrom(FlashcardViewModel::class.java) ->
                FlashcardViewModel(app, repository) as T
            modelClass.isAssignableFrom(PyqAndPracticeViewModel::class.java) ->
                PyqAndPracticeViewModel(app, repository) as T
            modelClass.isAssignableFrom(PlannerAndModulesViewModel::class.java) ->
                PlannerAndModulesViewModel(app, repository) as T
            modelClass.isAssignableFrom(TranslatorViewModel::class.java) ->
                TranslatorViewModel(app, repository) as T
            modelClass.isAssignableFrom(AiGeneratorViewModel::class.java) ->
                AiGeneratorViewModel(app, repository) as T
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
