@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)
package com.sortit.app.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.List
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import com.sortit.app.data.local.SessionManager
import com.sortit.app.model.BinStatus
import com.sortit.app.model.CampusBin
import com.sortit.app.model.UserRole
import com.sortit.app.model.WasteCategory
import com.sortit.app.ui.components.CategoryBadge
import com.sortit.app.ui.theme.SortItPrimary
import com.sortit.app.ui.theme.SortItSecondary
import com.sortit.app.ui.viewmodel.BinLocatorUiState
import com.sortit.app.ui.viewmodel.BinWithDistance
import com.sortit.app.ui.viewmodel.CampusBinLocatorViewModel

/**
 * Campus Waste Bin Locator Screen with Google Maps & ModalBottomSheet
 * Interactive campus map and station list for locating nearby recycling bins.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CampusBinLocatorScreen(
    customViewModel: CampusBinLocatorViewModel? = null
) {
    val context = LocalContext.current
    val app = context.applicationContext as android.app.Application
    val viewModel: CampusBinLocatorViewModel = customViewModel ?: viewModel(
        factory = object : androidx.lifecycle.ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                val db = com.sortit.app.data.local.SortItDatabase.getDatabase(app)
                val repo = com.sortit.app.data.repository.CampusBinRepositoryImpl.getInstance(db.campusBinDao())
                return CampusBinLocatorViewModel(app, repo) as T
            }
        }
    )
    val sessionManager = remember { SessionManager.getInstance(context) }
    val currentSession by sessionManager.currentSession.collectAsState()
    val uiState by viewModel.uiState.collectAsState()
    var showBottomSheet by remember { mutableStateOf(false) }

    // Lovely Professional University (LPU, Phagwara, Punjab) Campus Center (Block 34 CSE)
    val campusCenter = LatLng(31.2536, 75.7037)
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(campusCenter, 16.5f)
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            viewModel.fetchUserLocation()
        } else {
            Toast.makeText(context, "Location permission allows sorting bins by proximity to you.", Toast.LENGTH_SHORT).show()
        }
    }

    // Lifecycle effect: fetch GPS on initial load
    LaunchedEffect(Unit) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            viewModel.fetchUserLocation()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }
    }

    // Modal bottom sheet displaying station details and actions
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    if (showBottomSheet && uiState.selectedBin != null) {
        val bin = uiState.selectedBin!!
        ModalBottomSheet(
            onDismissRequest = {
                showBottomSheet = false
                viewModel.selectBin(null)
            },
            sheetState = sheetState
        ) {
            BinDetailSheetContent(
                bin = bin,
                userRole = currentSession.role,
                onUpdateStatus = { newStatus ->
                    viewModel.updateBinStatus(bin.id, newStatus)
                    when (newStatus) {
                        BinStatus.NEAR_FULL -> Toast.makeText(context, "⚠️ Marked '${bin.name}' as Filled!", Toast.LENGTH_SHORT).show()
                        BinStatus.OPERATIONAL -> Toast.makeText(context, "✅ Marked '${bin.name}' as Emptied & Operational!", Toast.LENGTH_SHORT).show()
                        BinStatus.MAINTENANCE -> Toast.makeText(context, "🛠️ Flagged fault for '${bin.name}'. Admin notified!", Toast.LENGTH_SHORT).show()
                    }
                },
                onOpenDirections = {
                    val geoUri = Uri.parse("geo:${bin.latitude},${bin.longitude}?q=${bin.latitude},${bin.longitude}(${Uri.encode(bin.name)})")
                    val intent = Intent(Intent.ACTION_VIEW, geoUri).apply {
                        setPackage("com.google.android.apps.maps")
                    }
                    if (intent.resolveActivity(context.packageManager) != null) {
                        context.startActivity(intent)
                    } else {
                        val browserIntent = Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse("https://www.google.com/maps/search/?api=1&query=${bin.latitude},${bin.longitude}")
                        )
                        context.startActivity(browserIntent)
                    }
                }
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Header & View Toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Campus Waste Bins",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${uiState.bins.size} collection stations registered",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(
                    onClick = { viewModel.fetchUserLocation() }
                ) {
                    if (uiState.isLocating) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Outlined.MyLocation, contentDescription = "My Location", tint = SortItPrimary)
                    }
                }

                FilledTonalIconButton(
                    onClick = { viewModel.toggleViewMode() }
                ) {
                    Icon(
                        imageVector = if (uiState.isMapMode) Icons.Outlined.List else Icons.Outlined.Map,
                        contentDescription = "Toggle View"
                    )
                }
            }
        }

        // Stream Filter Chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            item {
                FilterChip(
                    selected = uiState.selectedCategoryFilter == null,
                    onClick = { viewModel.setCategoryFilter(null) },
                    label = { Text("All Streams") }
                )
            }
            items(WasteCategory.entries) { category ->
                FilterChip(
                    selected = uiState.selectedCategoryFilter == category,
                    onClick = {
                        viewModel.setCategoryFilter(
                            if (uiState.selectedCategoryFilter == category) null else category
                        )
                    },
                    label = { Text(category.displayName) }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Main View: Map or List
        if (uiState.isMapMode) {
            Box(modifier = Modifier.fillMaxSize()) {
                GoogleMap(
                    modifier = Modifier.fillMaxSize(),
                    cameraPositionState = cameraPositionState,
                    uiSettings = MapUiSettings(
                        zoomControlsEnabled = true,
                        myLocationButtonEnabled = false
                    )
                ) {
                    uiState.bins.forEach { binWithDist ->
                        val bin = binWithDist.bin
                        val hue = when (bin.acceptedCategories.firstOrNull()) {
                            WasteCategory.ORGANIC_WET -> BitmapDescriptorFactory.HUE_GREEN
                            WasteCategory.RECYCLABLE_DRY, WasteCategory.PAPER_CARDBOARD -> BitmapDescriptorFactory.HUE_BLUE
                            WasteCategory.PLASTIC_METAL -> BitmapDescriptorFactory.HUE_ORANGE
                            WasteCategory.E_WASTE -> BitmapDescriptorFactory.HUE_RED
                            WasteCategory.GLASS -> BitmapDescriptorFactory.HUE_CYAN
                            else -> BitmapDescriptorFactory.HUE_ROSE
                        }

                        Marker(
                            state = MarkerState(position = LatLng(bin.latitude, bin.longitude)),
                            title = bin.name,
                            snippet = "${binWithDist.formattedDistance} • Tap for details",
                            icon = BitmapDescriptorFactory.defaultMarker(hue),
                            onClick = {
                                viewModel.selectBin(bin)
                                showBottomSheet = true
                                true
                            }
                        )
                    }
                }

                // Map Legend Overlay
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LegendItem("Green", "Organic", Color(0xFF2E7D32))
                        LegendItem("Blue", "Recycle", Color(0xFF1565C0))
                        LegendItem("Red", "E-Waste", Color(0xFFC62828))
                    }
                }
            }
        } else {
            // Proximity List View sorted by GPS Distance
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(uiState.bins, key = { it.bin.id }) { binWithDist ->
                    CampusBinCard(
                        binWithDist = binWithDist,
                        onClick = {
                            viewModel.selectBin(binWithDist.bin)
                            showBottomSheet = true
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun LegendItem(colorName: String, label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(8.dp).background(color, CircleShape))
        Text(text = label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun CampusBinCard(
    binWithDist: BinWithDistance,
    onClick: () -> Unit
) {
    val bin = binWithDist.bin
    val primaryColor = Color(bin.acceptedCategories.firstOrNull()?.hexColor ?: 0xFF1565C0)

    val (statusLabel, statusColor) = when (bin.status) {
        BinStatus.OPERATIONAL -> "OPERATIONAL" to Color(0xFF10B981)
        BinStatus.NEAR_FULL -> "FILLED / FULL" to Color(0xFFF59E0B)
        BinStatus.MAINTENANCE -> "FAULT / MAINTENANCE" to Color(0xFFEF4444)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(primaryColor.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.LocationOn,
                    contentDescription = null,
                    tint = primaryColor,
                    modifier = Modifier.size(26.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = bin.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = binWithDist.formattedDistance,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = SortItPrimary
                    )
                }
                Text(
                    text = "${bin.buildingCode} • ${bin.locationDescription}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        bin.acceptedCategories.take(2).forEach { cat ->
                            CategoryBadge(category = cat)
                        }
                    }
                    Surface(
                        color = statusColor.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = statusColor,
                            fontSize = 10.sp,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BinDetailSheetContent(
    bin: CampusBin,
    userRole: UserRole,
    onUpdateStatus: (BinStatus) -> Unit,
    onOpenDirections: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            ) {
                Text(
                    text = bin.name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${bin.buildingCode} • Lat: ${String.format("%.4f", bin.latitude)}, Lng: ${String.format("%.4f", bin.longitude)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                color = when (bin.status) {
                    BinStatus.OPERATIONAL -> Color(0xFFE8F5E9)
                    BinStatus.NEAR_FULL -> Color(0xFFFFF3E0)
                    BinStatus.MAINTENANCE -> Color(0xFFFFEBEE)
                },
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = when (bin.status) {
                        BinStatus.OPERATIONAL -> "OPERATIONAL"
                        BinStatus.NEAR_FULL -> "FILLED / FULL"
                        BinStatus.MAINTENANCE -> "MAINTENANCE / FAULT"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = when (bin.status) {
                        BinStatus.OPERATIONAL -> Color(0xFF2E7D32)
                        BinStatus.NEAR_FULL -> Color(0xFFE65100)
                        BinStatus.MAINTENANCE -> Color(0xFFC62828)
                    },
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        HorizontalDivider()

        Text(
            text = "Location Description:",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = bin.locationDescription,
            style = MaterialTheme.typography.bodyMedium
        )

        Text(
            text = "Accepted Segregation Streams:",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            bin.acceptedCategories.forEach { cat ->
                CategoryBadge(category = cat)
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Role-Based Clearance & Fault Resolution Actions
        Text(
            text = "Station Clearance & Maintenance Control",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        when (userRole) {
            UserRole.ADMIN -> {
                // Admin has full control, and can resolve maintenance faults before station can be used
                if (bin.status == BinStatus.MAINTENANCE) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = Color(0xFFEF4444).copy(alpha = 0.12f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Build, contentDescription = null, tint = Color(0xFFDC2626))
                                Text(
                                    text = "Station has an active FAULT. It cannot be filled or emptied until the fault is resolved.",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFB91C1C)
                                )
                            }
                        }

                        Button(
                            onClick = { onUpdateStatus(BinStatus.OPERATIONAL) },
                            modifier = Modifier.fillMaxWidth().height(46.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                        ) {
                            Icon(Icons.Default.BuildCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Resolve Fault & Restore Station", fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (bin.status == BinStatus.NEAR_FULL) {
                            Button(
                                onClick = { onUpdateStatus(BinStatus.OPERATIONAL) },
                                modifier = Modifier.fillMaxWidth().height(44.dp),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Mark Emptied", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Button(
                                onClick = { onUpdateStatus(BinStatus.NEAR_FULL) },
                                modifier = Modifier.fillMaxWidth().height(44.dp),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B))
                            ) {
                                Icon(Icons.Default.Report, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Mark Filled", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        OutlinedButton(
                            onClick = { onUpdateStatus(BinStatus.MAINTENANCE) },
                            modifier = Modifier.fillMaxWidth().height(42.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFEF4444))
                        ) {
                            Icon(Icons.Default.WarningAmber, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Flag Fault / Maintenance", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            UserRole.WORKER -> {
                // Worker can mark emptied or flag fault. When fault is flagged, fill/unfill is LOCKED until fault is resolved
                if (bin.status == BinStatus.MAINTENANCE) {
                    Surface(
                        color = Color(0xFFEF4444).copy(alpha = 0.12f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Engineering, contentDescription = null, tint = Color(0xFFDC2626))
                            Text(
                                text = "Station is marked with a FAULT. It cannot be filled or emptied until fault is verified and resolved by Admin.",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFB91C1C)
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (bin.status == BinStatus.NEAR_FULL) {
                            Button(
                                onClick = { onUpdateStatus(BinStatus.OPERATIONAL) },
                                modifier = Modifier.fillMaxWidth().height(44.dp),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Mark Emptied", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Surface(
                                color = Color(0xFF10B981).copy(alpha = 0.1f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().height(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("✅ Station is Empty & Operational", color = Color(0xFF047857), fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = { onUpdateStatus(BinStatus.MAINTENANCE) },
                            modifier = Modifier.fillMaxWidth().height(42.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFEF4444))
                        ) {
                            Icon(Icons.Default.WarningAmber, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Flag Fault / Damage", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            UserRole.STUDENT -> {
                // Student can report bin as filled or flag fault. When fault is flagged, fill/unfill is LOCKED
                if (bin.status == BinStatus.MAINTENANCE) {
                    Surface(
                        color = Color(0xFFEF4444).copy(alpha = 0.12f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFDC2626))
                            Text(
                                text = "Station is marked with a FAULT. It is locked and cannot be filled or emptied until maintenance resolves the fault.",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFB91C1C)
                            )
                        }
                    }
                } else if (bin.status == BinStatus.NEAR_FULL) {
                    Surface(
                        color = Color(0xFFF59E0B).copy(alpha = 0.12f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.AccessTime, contentDescription = null, tint = Color(0xFFD97706))
                            Text(
                                text = "Station marked filled. Assigned field worker has been dispatched.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFB45309)
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onUpdateStatus(BinStatus.NEAR_FULL) },
                            modifier = Modifier.fillMaxWidth().height(46.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B))
                        ) {
                            Icon(Icons.Default.Report, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Report Bin Filled", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = { onUpdateStatus(BinStatus.MAINTENANCE) },
                            modifier = Modifier.fillMaxWidth().height(42.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFEF4444))
                        ) {
                            Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Flag Fault / Damage", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Button(
            onClick = onOpenDirections,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = SortItPrimary)
        ) {
            Icon(Icons.Outlined.Directions, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Open Directions in Maps", fontWeight = FontWeight.Bold)
        }
    }
}
