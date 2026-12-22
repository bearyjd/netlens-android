package com.ventouxlabs.netlens.feature.wifi.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ventouxlabs.netlens.feature.wifi.R
import com.ventouxlabs.netlens.feature.wifi.engine.BandRating
import com.ventouxlabs.netlens.feature.wifi.engine.ChannelCrowding
import com.ventouxlabs.netlens.feature.wifi.engine.ChannelRating
import com.ventouxlabs.netlens.feature.wifi.engine.channelRuns
import java.util.Locale

/** Crowding of each channel in one band, with the age and the limits of the scan behind it. */
@Composable
internal fun ChannelRatingCard(
    rating: BandRating,
    captured: String,
    isEarlierResults: Boolean,
    modifier: Modifier = Modifier,
) {
    val (unseen, seen) = rating.channels.partition { it.crowding == ChannelCrowding.NONE_SEEN }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column {
                Text(
                    text = stringResource(R.string.wifi_rating_title, rating.band.label),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.semantics { heading() },
                )
                if (isEarlierResults) {
                    Text(
                        text = stringResource(R.string.wifi_rating_earlier),
                        style = MaterialTheme.typography.bodySmall,
                        color = muted,
                    )
                }
                Text(text = captured, style = MaterialTheme.typography.labelSmall, color = muted)
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                items(seen, key = { "channel-rating-${it.channel}" }) { ChannelCell(it) }
            }
            if (unseen.isNotEmpty()) {
                Column(modifier = Modifier.semantics(mergeDescendants = true) {}) {
                    Text(
                        text = stringResource(R.string.wifi_rating_none_seen),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        text = channelRuns(unseen.map { it.channel }, rating.band),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
            if (rating.partiallyKnown > 0) {
                Text(
                    text = pluralStringResource(
                        R.plurals.wifi_rating_partial, rating.partiallyKnown, rating.partiallyKnown,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = muted,
                )
            }
            Text(
                text = stringResource(R.string.wifi_rating_limits),
                style = MaterialTheme.typography.bodySmall,
                color = muted,
            )
        }
    }
}

@Composable
private fun ChannelCell(rating: ChannelRating) {
    val label = crowdingLabel(rating.crowding)?.let { stringResource(it) }.orEmpty()
    val networks = pluralStringResource(R.plurals.wifi_rating_networks, rating.networks, rating.networks)
    val description = stringResource(
        R.string.wifi_rating_cell_description,
        rating.channel,
        label.lowercase(Locale.getDefault()),
        networks,
    )
    // One spoken phrase per channel, with "Ch" written out.
    Column(modifier = Modifier.clearAndSetSemantics { contentDescription = description }) {
        Text(
            text = stringResource(R.string.wifi_rating_channel, rating.channel),
            style = MaterialTheme.typography.labelSmall,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = networks,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@StringRes
private fun crowdingLabel(crowding: ChannelCrowding): Int? = when (crowding) {
    ChannelCrowding.NONE_SEEN -> null
    ChannelCrowding.LIGHT -> R.string.wifi_rating_light
    ChannelCrowding.MODERATE -> R.string.wifi_rating_moderate
    ChannelCrowding.HEAVY -> R.string.wifi_rating_heavy
}
