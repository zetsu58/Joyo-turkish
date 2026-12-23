package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.remote.PublicProfileDto

/**
 * Privacy-aware public profile summary.
 *
 * This component only renders fields explicitly returned by the public-profile API.
 * It never accepts or displays an account ID, email address or birth date.
 * Hidden age is represented by a null value and is not rendered.
 */
@Composable
fun PublicProfileSummaryCard(
    profile: PublicProfileDto,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = profile.displayName,
                style = MaterialTheme.typography.titleLarge
            )

            val location = listOf(profile.city, profile.country)
                .filter { it.isNotBlank() }
                .joinToString(" · ")
            if (location.isNotBlank()) {
                Text(
                    text = location,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            profile.age?.let { visibleAge ->
                Text(
                    text = "$visibleAge yaş",
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            if (profile.bio.isNotBlank()) {
                Text(
                    text = profile.bio,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}
