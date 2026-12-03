package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import com.google.firebase.firestore.FirebaseFirestore
import edu.virginia.cs4720.sgw5ne.finalproject.data.PhotoStore

/**
 * A full-size photo saved in Firestore at [photoPath]: shows [thumb] (already loaded with the
 * listing) straight away, with a spinner, until the full photo arrives.
 */
@Composable
fun StoredPhoto(
    photoPath: String,
    thumb: ByteArray,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
) {
    val full by produceState<ByteArray?>(initialValue = null, photoPath) {
        value = runCatching { PhotoStore.load(FirebaseFirestore.getInstance(), photoPath) }.getOrNull()
    }
    Box(contentAlignment = Alignment.Center, modifier = modifier) {
        AsyncImage(
            model = full ?: thumb,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = Modifier.fillMaxSize()
        )
        if (full == null) CircularProgressIndicator()
    }
}
