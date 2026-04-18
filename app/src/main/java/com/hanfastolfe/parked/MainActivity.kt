package com.hanfastolfe.parked

import android.Manifest
import android.os.Bundle
import android.text.format.DateUtils
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.core.graphics.toColorInt
import coil.compose.AsyncImage
import com.hanfastolfe.parked.ui.theme.ParkedGreen
import com.hanfastolfe.parked.ui.theme.ParkedTheme
import androidx.compose.ui.platform.LocalConfiguration
import android.content.res.Configuration
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ParkedTheme {
                MainScreen()
            }
        }
    }
}

@Composable
fun MainScreen(viewModel: ParkedViewModel = viewModel()) {
    val navController = rememberNavController()

    NavHost(navController = navController, startDestination = "main") {
        composable("main") {
            ParkedMainView(
                viewModel = viewModel,
                onConfigClick = { navController.navigate("config") },
                onScanClick = { navController.navigate("scan?scope=all") },
                onLotClick = { orgIndex, lotIndex ->
                    navController.navigate("lot/$orgIndex/$lotIndex")
                }
            )
        }
        composable("config") {
            ConfigView(
                viewModel = viewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable(
            "lot/{orgIndex}/{lotIndex}",
            arguments = listOf(
                navArgument("orgIndex") { type = NavType.IntType },
                navArgument("lotIndex") { type = NavType.IntType }
            )
        ) { backStackEntry ->
            val orgIndex = backStackEntry.arguments?.getInt("orgIndex") ?: 0
            val lotIndex = backStackEntry.arguments?.getInt("lotIndex") ?: 0
            val org = viewModel.organizations.getOrNull(orgIndex)
            val lot = org?.lots?.getOrNull(lotIndex)
            if (lot != null) {
                LotDetailView(
                    org = org,
                    lot = lot,
                    viewModel = viewModel,
                    onScanClick = { navController.navigate("scan?scope=lot&orgIndex=$orgIndex&lotIndex=$lotIndex") },
                    onBack = { navController.popBackStack() }
                )
            }
        }
        composable(
            "scan?scope={scope}&orgIndex={orgIndex}&lotIndex={lotIndex}",
            arguments = listOf(
                navArgument("scope") { type = NavType.StringType; defaultValue = "all" },
                navArgument("orgIndex") { type = NavType.IntType; defaultValue = -1 },
                navArgument("lotIndex") { type = NavType.IntType; defaultValue = -1 }
            )
        ) { backStackEntry ->
            val scope = backStackEntry.arguments?.getString("scope") ?: "all"
            val orgIdx = backStackEntry.arguments?.getInt("orgIndex") ?: -1
            val lotIdx = backStackEntry.arguments?.getInt("lotIndex") ?: -1
            
            var cameraPermissionGranted by remember { mutableStateOf(false) }
            val launcher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { isGranted ->
                cameraPermissionGranted = isGranted
            }
            
            LaunchedEffect(Unit) {
                launcher.launch(Manifest.permission.CAMERA)
            }

            if (cameraPermissionGranted) {
                LicensePlateReader(
                    viewModel = viewModel,
                    scope = scope,
                    targetOrgIndex = if (orgIdx != -1) orgIdx else null,
                    targetLotIndex = if (lotIdx != -1) lotIdx else null,
                    onPlateDetected = { /* Optional: show toast */ },
                    onSearchResults = { results ->
                        viewModel.lastSearchResults.clear()
                        viewModel.lastSearchResults.addAll(results)
                        navController.navigate("results")
                    }
                )
            }
        }
        composable("results") {
            SearchResultsView(
                results = viewModel.lastSearchResults,
                onBack = { navController.popBackStack() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ParkedMainView(
    viewModel: ParkedViewModel,
    onConfigClick: () -> Unit,
    onScanClick: () -> Unit,
    onLotClick: (Int, Int) -> Unit
) {
    var expandedOrgIndex by remember { mutableIntStateOf(-1) }
    var menuExpanded by remember { mutableStateOf(false) }

    val lastUpdated = viewModel.lastUpdated.value
    val relativeTime = if (lastUpdated != null) {
        DateUtils.getRelativeTimeSpanString(
            lastUpdated,
            System.currentTimeMillis(),
            DateUtils.MINUTE_IN_MILLIS
        ).toString()
    } else {
        "never"
    }

    val isDarkMode = isSystemInDarkTheme()
    val squircleColor = if (isDarkMode) Color.Black else Color.White

    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    Scaffold(
        topBar = {
            if (!isLandscape) {
                TopAppBar(
                    title = { },
                    navigationIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box {
                                IconButton(onClick = { menuExpanded = true }) {
                                    Icon(Icons.Default.Menu, contentDescription = "Menu")
                                }
                                DropdownMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Settings...") },
                                        onClick = {
                                            menuExpanded = false
                                            onConfigClick()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text("Refresh... $relativeTime")
                                                if (viewModel.lastRefreshSuccess.value != null) {
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Icon(
                                                        imageVector = if (viewModel.lastRefreshSuccess.value == true)
                                                            Icons.Default.CheckCircle else Icons.Default.Warning,
                                                        contentDescription = null,
                                                        tint = if (viewModel.lastRefreshSuccess.value == true)
                                                            Color.Green else Color.Red,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            viewModel.refreshAll()
                                        },
                                        enabled = viewModel.sites.isNotEmpty()
                                    )
                                }
                            }
                            IconButton(onClick = onScanClick) {
                                Icon(Icons.Default.PhotoCamera, contentDescription = "Camera")
                            }
                        }
                    },
                    actions = {
                        Image(
                            painter = painterResource(id = R.drawable.ic_parked_logo),
                            contentDescription = "Parked Logo",
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .size(40.dp)
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = ParkedGreen,
                        navigationIconContentColor = Color.White,
                        actionIconContentColor = Color.White
                    )
                )
            }
        }
    ) { padding ->
        Row(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            if (isLandscape) {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .background(ParkedGreen)
                        .statusBarsPadding()
                        .width(64.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(
                                Icons.Default.Menu,
                                contentDescription = "Menu",
                                tint = Color.White
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Settings...") },
                                onClick = {
                                    menuExpanded = false
                                    onConfigClick()
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Refresh... $relativeTime")
                                        if (viewModel.lastRefreshSuccess.value != null) {
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Icon(
                                                imageVector = if (viewModel.lastRefreshSuccess.value == true)
                                                    Icons.Default.CheckCircle else Icons.Default.Warning,
                                                contentDescription = null,
                                                tint = if (viewModel.lastRefreshSuccess.value == true)
                                                    Color.Green else Color.Red,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                },
                                onClick = {
                                    menuExpanded = false
                                    viewModel.refreshAll()
                                },
                                enabled = viewModel.sites.isNotEmpty()
                            )
                        }
                    }
                    IconButton(onClick = onScanClick) {
                        Icon(
                            Icons.Default.PhotoCamera,
                            contentDescription = "Camera",
                            tint = Color.White
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Image(
                        painter = painterResource(id = R.drawable.ic_parked_logo),
                        contentDescription = "Parked Logo",
                        modifier = Modifier
                            .padding(bottom = 8.dp)
                            .size(40.dp)
                    )
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                if (viewModel.isInitialLoading.value) {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                } else if (viewModel.sites.isEmpty()) {
                    Text(
                        text = "You need to add some parking lots...",
                        modifier = Modifier.align(Alignment.Center).padding(32.dp),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 360.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(viewModel.organizations.size) { orgIndex ->
                            val org = viewModel.organizations[orgIndex]
                            OrganizationAccordionItem(
                                org = org,
                                viewModel = viewModel,
                                isExpanded = expandedOrgIndex == orgIndex,
                                onToggle = {
                                    expandedOrgIndex = if (expandedOrgIndex == orgIndex) -1 else orgIndex
                                },
                                onLotClick = { lotIndex -> onLotClick(orgIndex, lotIndex) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun OrganizationAccordionItem(
    org: OrganizationConfig,
    viewModel: ParkedViewModel,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    onLotClick: (Int) -> Unit
) {
    val bgColor = remember(org.color) {
        try {
            if (org.color != null) Color(org.color.toColorInt())
            else Color(0xFF424242)
        } catch (e: Exception) {
            Color(0xFF424242)
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth().padding(8.dp).clickable { onToggle() }
    ) {
        Column {
            Box(modifier = Modifier.fillMaxWidth().height(120.dp).background(bgColor)) {
                AsyncImage(
                    model = viewModel.getLocalFileIfDownloaded(org.localBannerFile),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Surface(
                    color = Color.Black.copy(alpha = 0.5f),
                    modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AsyncImage(
                            model = viewModel.getLocalFileIfDownloaded(org.localLogoFile),
                            contentDescription = null,
                            modifier = Modifier.padding(8.dp).size(40.dp)
                        )
                        Text(
                            text = org.name,
                            color = Color.White,
                            modifier = Modifier.padding(8.dp),
                            style = MaterialTheme.typography.headlineSmall
                        )
                    }
                }
            }
            
            if (isExpanded) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 100.dp),
                    modifier = Modifier.heightIn(max = 400.dp).padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(org.lots.size) { lotIndex ->
                        val lot = org.lots[lotIndex]
                        LotGridItem(
                            lot = lot,
                            viewModel = viewModel,
                            onClick = { onLotClick(lotIndex) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LotGridItem(lot: ParkingLot, viewModel: ParkedViewModel, onClick: () -> Unit) {
    val lotColor = remember(lot.color) {
        try {
            if (lot.color != null) Color(lot.color.toColorInt())
            else Color.Transparent
        } catch (e: Exception) {
            Color.Transparent
        }
    }

    val contentColor = MaterialTheme.colorScheme.onSurface

    Card(
        modifier = Modifier.fillMaxWidth().clickable { onClick() }
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth().padding(8.dp)
        ) {
            val localFile = viewModel.getLocalFileIfDownloaded(lot.localLogoFile)
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .border(
                        width = 2.dp,
                        color = contentColor,
                        shape = RoundedCornerShape(20.dp),
                    )
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (localFile == null) lotColor else Color.Transparent)
            ) {
                if (localFile != null) {
                    AsyncImage(
                        model = localFile,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = lot.name,
                color = contentColor,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfigView(viewModel: ParkedViewModel, onBack: () -> Unit) {
    var url by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isAdding by remember { mutableStateOf(false) }
    var showDuplicateDialog by remember { mutableStateOf(false) }
    var siteToDelete by remember { mutableStateOf<Pair<Int, Site>?>(null) }
    var showAddForm by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    if (siteToDelete != null) {
        AlertDialog(
            onDismissRequest = { siteToDelete = null },
            title = { Text("Delete Site") },
            text = { Text("Are you sure you want to delete this site?") },
            confirmButton = {
                TextButton(onClick = {
                    siteToDelete?.let { viewModel.deleteSite(it.first) }
                    siteToDelete = null
                }) { Text("Delete", color = Color.Red) }
            },
            dismissButton = {
                TextButton(onClick = { siteToDelete = null }) { Text("Cancel") }
            }
        )
    }

    if (showDuplicateDialog) {
        AlertDialog(
            onDismissRequest = { showDuplicateDialog = false },
            title = { Text("Duplicate URL") },
            text = { Text("A site with this URL already exists. What would you like to do?") },
            confirmButton = {
                TextButton(onClick = {
                    showDuplicateDialog = false
                    isAdding = true
                    url = url.trim().replace(" ", "")
                    scope.launch {
                        val error = viewModel.updateExistingSite(Site(url, user, pass))
                        if (error == null) {
                            url = ""; user = ""; pass = ""
                            showAddForm = false
                        }
                        errorMessage = error
                        isAdding = false
                    }
                }) { Text("Update") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        showDuplicateDialog = false
                        url = ""; user = ""; pass = ""
                        errorMessage = null
                        showAddForm = false
                    }) { Text("Cancel") }
                    TextButton(onClick = {
                        showDuplicateDialog = false
                    }) { Text("Continue editing...") }
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Configuration") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { 
                        url = ""; user = ""; pass = ""; errorMessage = null
                        showAddForm = true 
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF2E7D32),
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(8.dp),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Site")
                }
            }

            if (showAddForm || isAdding) {
                Card(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        val fieldColors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = if (errorMessage != null) Color(0xFFFFEBEE) else Color.Transparent,
                            unfocusedContainerColor = if (errorMessage != null) Color(0xFFFFEBEE) else Color.Transparent,
                            errorContainerColor = Color(0xFFFFEBEE)
                        )

                        OutlinedTextField(
                            value = url,
                            onValueChange = { url = it; errorMessage = null },
                            label = { Text("URL") },
                            modifier = Modifier.fillMaxWidth(),
                            isError = errorMessage != null,
                            colors = fieldColors,
                            enabled = !isAdding
                        )
                        OutlinedTextField(
                            value = user,
                            onValueChange = { user = it; errorMessage = null },
                            label = { Text("Username") },
                            modifier = Modifier.fillMaxWidth(),
                            isError = errorMessage != null,
                            colors = fieldColors,
                            enabled = !isAdding
                        )
                        OutlinedTextField(
                            value = pass,
                            onValueChange = { pass = it; errorMessage = null },
                            label = { Text("Password") },
                            modifier = Modifier.fillMaxWidth(),
                            isError = errorMessage != null,
                            colors = fieldColors,
                            visualTransformation = PasswordVisualTransformation(),
                            enabled = !isAdding
                        )
                        
                        Spacer(modifier = Modifier.height(16.dp))
                        
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    val sanitizedUrl = url.trim().replace(" ", "")
                                    url = sanitizedUrl
                                    if (viewModel.sites.any { it.second.url == sanitizedUrl }) {
                                        showDuplicateDialog = true
                                    } else {
                                        isAdding = true
                                        scope.launch {
                                            val error = viewModel.tryAddSite(Site(sanitizedUrl, user, pass))
                                            if (error == null) {
                                                url = ""; user = ""; pass = ""
                                                showAddForm = false
                                            }
                                            errorMessage = error
                                            isAdding = false
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                enabled = !isAdding && url.isNotBlank()
                            ) {
                                if (isAdding) CircularProgressIndicator(modifier = Modifier.size(24.dp))
                                else Text("Save Site")
                            }

                            if (!isAdding) {
                                OutlinedButton(
                                    onClick = { showAddForm = false; errorMessage = null },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Cancel")
                                }
                            }
                        }

                        errorMessage?.let {
                            Text(
                                text = it,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(top = 8.dp),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            Text(
                "Managed Sites",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.titleMedium
            )

            LazyColumn(modifier = Modifier.weight(1f)) {
                items(viewModel.sites) { siteEntry ->
                    val site = siteEntry.second
                    val org = viewModel.organizations.find { it.site.url == site.url }
                    ListItem(
                        headlineContent = { Text(org?.name ?: "Unknown Organization") },
                        supportingContent = { Text(site.url) },
                        trailingContent = {
                            Row {
                                IconButton(onClick = {
                                    url = site.url
                                    user = site.username
                                    pass = site.password
                                    errorMessage = null
                                    showAddForm = true
                                }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit")
                                }
                                IconButton(onClick = { viewModel.refreshSingleSite(site) }) {
                                    Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                                }
                                IconButton(onClick = { siteToDelete = siteEntry }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color.Red)
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LotDetailView(
    org: OrganizationConfig,
    lot: ParkingLot,
    viewModel: ParkedViewModel,
    onScanClick: () -> Unit,
    onBack: () -> Unit
) {
    var allowedPlates by remember { mutableStateOf<List<AllowedPlate>>(emptyList()) }
    var visitorPlates by remember { mutableStateOf<List<VisitorPlate>>(emptyList()) }
    var watchedPlates by remember { mutableStateOf<List<AllowedPlate>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var tabIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(lot) {
        isLoading = true
        allowedPlates = viewModel.fetchAllowedPlates(lot, org.site)
        visitorPlates = viewModel.fetchVisitorPlates(lot, org.site)
        watchedPlates = viewModel.fetchWatchedPlates(lot, org.site)
        isLoading = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(lot.name) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onScanClick) {
                        Icon(Icons.Default.PhotoCamera, contentDescription = "Scan Plate")
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            PrimaryTabRow(selectedTabIndex = tabIndex) {
                Tab(
                    selected = tabIndex == 0, 
                    onClick = { tabIndex = 0 }, 
                    text = { 
                        Text(
                            "Allowed",
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize * 1.25f)
                        ) 
                    }
                )
                Tab(
                    selected = tabIndex == 1, 
                    onClick = { tabIndex = 1 }, 
                    text = { 
                        Text(
                            "Visitors",
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize * 1.25f)
                        ) 
                    }
                )
                if (lot.watchedListUrl != null) {
                    Tab(
                        selected = tabIndex == 2, 
                        onClick = { tabIndex = 2 }, 
                        text = { 
                            Text(
                                "Watched",
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize * 1.25f)
                            ) 
                        }
                    )
                }
            }

            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                when (tabIndex) {
                    0 -> AllowedPlatesList(allowedPlates)
                    1 -> VisitorPlatesList(visitorPlates)
                    2 -> WatchedPlatesList(watchedPlates)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchResultsView(results: List<MatchedPlate>, onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Search Results") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        val grouped = results.groupBy { it.siteName }.mapValues { siteEntry ->
            siteEntry.value.groupBy { it.lotName }.mapValues { lotEntry ->
                lotEntry.value.groupBy { it.listType }
            }
        }

        LazyColumn(modifier = Modifier.padding(padding).fillMaxSize()) {
            grouped.forEach { (siteName, lots) ->
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = siteName,
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(16.dp),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                lots.forEach { (lotName, lists) ->
                    item {
                        Text(
                            text = lotName,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    lists.forEach { (listType, plates) ->
                        item {
                            Text(
                                text = listType,
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                        items(plates) { plate ->
                            ListItem(
                                headlineContent = { Text(plate.plate, fontWeight = FontWeight.Bold) },
                                supportingContent = { Text(plate.note) },
                                modifier = Modifier.padding(start = 16.dp),
                                colors = if (plate.listType == "Watched") ListItemDefaults.colors(
                                    containerColor = Color(0xFFFFEBEE),
                                    headlineColor = Color(0xFFC62828)
                                ) else ListItemDefaults.colors()
                            )
                            HorizontalDivider(modifier = Modifier.padding(start = 32.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AllowedPlatesList(plates: List<AllowedPlate>) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(plates) { plate ->
            ListItem(
                headlineContent = { 
                    Text(
                        plate.plate, 
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.headlineSmall.copy(fontSize = MaterialTheme.typography.headlineSmall.fontSize * 1.25f)
                    ) 
                },
                supportingContent = { 
                    Text(
                        plate.note,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = MaterialTheme.typography.bodyMedium.fontSize * 1.25f)
                    ) 
                }
            )
            HorizontalDivider()
        }
    }
}

@Composable
fun WatchedPlatesList(plates: List<AllowedPlate>) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(plates) { plate ->
            ListItem(
                headlineContent = { 
                    Text(
                        plate.plate, 
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.headlineSmall.copy(fontSize = MaterialTheme.typography.headlineSmall.fontSize * 1.25f)
                    ) 
                },
                supportingContent = { 
                    Text(
                        plate.note,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = MaterialTheme.typography.bodyMedium.fontSize * 1.25f)
                    ) 
                },
                colors = ListItemDefaults.colors(
                    containerColor = Color(0xFFFFEBEE),
                    headlineColor = Color(0xFFC62828)
                )
            )
            HorizontalDivider()
        }
    }
}

@Composable
fun VisitorPlatesList(plates: List<VisitorPlate>) {
    val context = LocalContext.current
    var current by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (isActive) {
            delay(60_000L)
            current = System.currentTimeMillis()
        }
    }
    
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(plates) { plate ->
            val backgroundColor = when {
                current < plate.fromTimestamp -> Color(0xFFFFF3E0)
                current in plate.fromTimestamp..plate.toTimestamp -> Color(0xFFE8F5E9)
                else -> {
                    val diffMs = current - plate.toTimestamp
                    val steps = (diffMs / (30 * 60 * 1000L)).coerceAtMost(24L)
                    val fraction = steps / 24f
                    val g = (235 * (1f - fraction)).toInt()
                    val b = (238 * (1f - fraction)).toInt()
                    Color(255, g, b)
                }
            }
            
            val luminance = 0.299 * backgroundColor.red + 0.587 * backgroundColor.green + 0.114 * backgroundColor.blue
            val useWhiteText = luminance < 0.5
            val contentColor = if (useWhiteText) Color.White else Color(0xFF1C1B1F)
            val secondaryContentColor = if (useWhiteText) Color(0xFFD1D1D1) else Color(0xFF49454F)

            ListItem(
                headlineContent = { 
                    Text(
                        plate.plate, 
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.headlineSmall.copy(fontSize = MaterialTheme.typography.headlineSmall.fontSize * 1.25f)
                    ) 
                },
                overlineContent = { 
                    val flags = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_ALL
                    Text(
                        "${DateUtils.formatDateTime(context, plate.fromTimestamp, flags)} - " +
                         DateUtils.formatDateTime(context, plate.toTimestamp, flags),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize * 1.25f)
                    )
                },
                supportingContent = { 
                    Text(
                        plate.note,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = MaterialTheme.typography.bodyMedium.fontSize * 1.25f)
                    ) 
                },
                colors = ListItemDefaults.colors(
                    containerColor = backgroundColor,
                    headlineColor = contentColor,
                    overlineColor = secondaryContentColor,
                    supportingColor = secondaryContentColor
                )
            )
            HorizontalDivider()
        }
    }
}
