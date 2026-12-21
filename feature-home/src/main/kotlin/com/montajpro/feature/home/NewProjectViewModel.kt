package com.montajpro.feature.home

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.montajpro.core.domain.CreateProjectWithMedia
import com.montajpro.core.model.MediaRef
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface NewProjectState {
    data object Choosing : NewProjectState

    data object Creating : NewProjectState

    data class Created(val projectId: String) : NewProjectState

    data object Failed : NewProjectState
}

/** Turns the media chosen for "new project" into a saved project. */
@HiltViewModel
class NewProjectViewModel @Inject constructor(
    private val createProject: CreateProjectWithMedia,
) : ViewModel() {

    private val mutableState = MutableStateFlow<NewProjectState>(NewProjectState.Choosing)
    val state: StateFlow<NewProjectState> = mutableState.asStateFlow()

    fun create(name: String, media: List<MediaRef>, photoUs: Long? = null) {
        if (media.isEmpty() || mutableState.value == NewProjectState.Creating) return
        mutableState.value = NewProjectState.Creating
        viewModelScope.launch {
            mutableState.value = try {
                NewProjectState.Created(createProject(name, media, photoUs).id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MontajHome", "Could not create the project", e)
                NewProjectState.Failed
            }
        }
    }
}
