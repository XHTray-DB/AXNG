package com.v2ray.ang.ui.mobile.main.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.v2ray.ang.R
import com.v2ray.ang.firevpn.FireVpnDashboardSnapshot
import com.v2ray.ang.firevpn.FireVpnLocation
import com.v2ray.ang.firevpn.FireVpnSelectionMode
import com.v2ray.ang.firevpn.fireVpnCountryFlag
import com.v2ray.ang.firevpn.fireVpnSelectionMode
import com.v2ray.ang.firevpn.sortFireVpnLocationsByLatency
import java.util.Locale

@Composable
internal fun FireVpnLocationsGroup(
    snapshot: FireVpnDashboardSnapshot?,
    isLoading: Boolean,
    isApplyingLocation: Boolean,
    error: String,
    contentPadding: PaddingValues,
    onRetry: () -> Unit,
    onSelectLocation: (String) -> Unit,
) {
    var searchQuery by remember { mutableStateOf("") }
    val query = searchQuery.trim()
    val locations = remember(snapshot?.locations) {
        sortFireVpnLocationsByLatency(snapshot?.locations.orEmpty())
    }
    val visibleLocations = if (query.isBlank()) locations else locations.filter { location ->
        listOf(location.name, location.city, location.code).any { it.contains(query, ignoreCase = true) }
    }
    val selectedMode = fireVpnSelectionMode(snapshot?.selectedCountry.orEmpty())

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 14.dp,
            top = 10.dp,
            end = 14.dp,
            bottom = contentPadding.calculateBottomPadding() + 12.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "firevpn-group-header") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    stringResource(R.string.main_firevpn_group_title),
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                )
                Text(
                    stringResource(R.string.main_firevpn_group_description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (error.isNotBlank()) {
            item(key = "firevpn-location-error") {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        error,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }

        if (snapshot == null) {
            item(key = "firevpn-location-unavailable") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (isLoading) CircularProgressIndicator()
                        Text(
                            stringResource(
                                if (isLoading) R.string.main_firevpn_locations_loading
                                else R.string.main_firevpn_locations_unavailable,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (!isLoading) {
                            Button(onClick = onRetry, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.main_firevpn_locations_retry))
                            }
                        }
                    }
                }
            }
        } else {
            item(key = "firevpn-location-automatic-recommended") {
                FireVpnAutomaticLocationRow(
                    title = stringResource(R.string.main_firevpn_location_recommended),
                    subtitle = stringResource(R.string.main_firevpn_location_recommended_subtitle),
                    selected = selectedMode == FireVpnSelectionMode.RECOMMENDED,
                    enabled = !isApplyingLocation,
                    isApplying = isApplyingLocation,
                    onClick = { onSelectLocation("") },
                )
            }
            item(key = "firevpn-location-automatic-fastest") {
                FireVpnAutomaticLocationRow(
                    title = stringResource(R.string.main_firevpn_location_fastest),
                    subtitle = stringResource(R.string.main_firevpn_location_fastest_subtitle),
                    selected = selectedMode == FireVpnSelectionMode.FASTEST,
                    enabled = !isApplyingLocation,
                    isApplying = isApplyingLocation,
                    onClick = { onSelectLocation("fastest") },
                )
            }
            if (locations.isNotEmpty()) {
                item(key = "firevpn-location-search") {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text(stringResource(R.string.main_firevpn_locations_search)) },
                    )
                }
            }
            if (visibleLocations.isEmpty()) {
                item(key = "firevpn-location-empty") {
                    Text(
                        stringResource(
                            if (locations.isEmpty()) R.string.main_firevpn_locations_empty
                            else R.string.main_firevpn_locations_no_match,
                        ),
                        modifier = Modifier.padding(vertical = 8.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(
                    items = visibleLocations,
                    key = { location -> "firevpn-location-${location.code.uppercase(Locale.ROOT)}" },
                ) { location ->
                    FireVpnLocationRow(
                        location = location,
                        selected = selectedMode == FireVpnSelectionMode.MANUAL &&
                            snapshot.selectedCountry.equals(location.code, ignoreCase = true),
                        enabled = !isApplyingLocation,
                        onClick = { onSelectLocation(location.code) },
                    )
                }
            }
        }
    }
}

@Composable
private fun FireVpnAutomaticLocationRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    enabled: Boolean,
    isApplying: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) colors.primaryContainer else colors.surfaceContainerHigh,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = selected, onClick = onClick, enabled = enabled)
            Column(Modifier.weight(1f).padding(start = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            if (isApplying) CircularProgressIndicator()
        }
    }
}

@Composable
private fun FireVpnLocationRow(
    location: FireVpnLocation,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) colors.primaryContainer else colors.surfaceContainerHigh,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            RadioButton(selected = selected, onClick = onClick, enabled = enabled)
            Surface(
                color = colors.secondaryContainer,
                shape = CircleShape,
            ) {
                Text(
                    fireVpnCountryFlag(location.code).ifBlank { location.code.take(2).uppercase(Locale.ROOT) },
                    modifier = Modifier.padding(8.dp),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSecondaryContainer,
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    if (location.city.isBlank()) location.name else stringResource(
                        R.string.main_firevpn_location_city_name,
                        location.name,
                        location.city,
                    ),
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    location.code.uppercase(Locale.ROOT) + if (location.recommended) {
                        " · ${stringResource(R.string.main_firevpn_location_provider_recommended)}"
                    } else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            Text(
                if (location.pingMs > 0) stringResource(R.string.main_firevpn_location_delay, location.pingMs)
                else "—",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = if (location.pingMs > 0) colors.secondary else colors.onSurfaceVariant,
            )
        }
    }
}
