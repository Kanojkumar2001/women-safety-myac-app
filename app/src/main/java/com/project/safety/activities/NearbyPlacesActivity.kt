package com.project.safety.activities

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import android.location.Geocoder
import android.view.Gravity
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.OnMapReadyCallback
import com.google.android.gms.maps.SupportMapFragment
import com.google.android.gms.maps.model.*
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.firebase.firestore.FirebaseFirestore
import com.project.safety.R
import com.project.safety.models.SafePlace
import com.project.safety.models.SafePlaceType
import com.project.safety.services.NetworkAwareSmsService
import com.project.safety.utils.OfflineCacheManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * NearbyPlacesActivity
 *
 * Shows the user a list of nearby safe locations:
 *   🚓 Police Stations
 *   🏥 Hospitals
 *   🏠 Shelters / Trusted Homes
 *
 * Data source priority:
 *   1. Firestore (online)  → also caches results for offline use
 *   2. Local cache          → shown when offline
 *
 * Each row shows distance + navigate button that opens Google Maps navigation.
 */
class NearbyPlacesActivity : AppCompatActivity(), OnMapReadyCallback {
    
    private var googleMap: GoogleMap? = null
    private var mapFragment: SupportMapFragment? = null

    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var db: FirebaseFirestore
    private lateinit var recyclerView: RecyclerView
    private lateinit var progressBar: ProgressBar
    private lateinit var tvStatus: TextView
    private lateinit var tvOfflineBanner: TextView
    private lateinit var filterGroup: RadioGroup

    private val allPlaces = mutableListOf<SafePlace>()
    private var currentLat = 0.0
    private var currentLng = 0.0
    private var activeFilter: SafePlaceType? = null
    private var lastSearchedCity: String? = null

    private val LOCATION_PERM_CODE = 301

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildLayout())

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        db = FirebaseFirestore.getInstance()

        setupFilterButtons()

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            == PackageManager.PERMISSION_GRANTED) {
            fetchLocationAndLoad()
        } else {
            ActivityCompat.requestPermissions(this,
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), LOCATION_PERM_CODE)
        }
    }

    // ──────────────────────────────────────────────────────────────────────────
    // Layout (built programmatically to avoid needing a new XML file)
    // ──────────────────────────────────────────────────────────────────────────

    private fun buildLayout(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, 0)
            setBackgroundColor(0xFF121212.toInt())
        }

        // Toolbar
        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(0xFF8B0000.toInt())
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        val btnBack = ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_media_previous)
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            setColorFilter(android.graphics.Color.WHITE)
            setOnClickListener { finish() }
        }
        val tvTitle = TextView(this).apply {
            text = "🗺️ Nearby Safe Places"
            textSize = 18f
            setTextColor(android.graphics.Color.WHITE)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setPadding(dp(12), 0, 0, 0)
        }
        toolbar.addView(btnBack, LinearLayout.LayoutParams(dp(40), dp(40)))
        toolbar.addView(tvTitle)
        root.addView(toolbar)

        // Offline banner
        tvOfflineBanner = TextView(this).apply {
            text = "📶 Offline mode – showing cached safe places"
            textSize = 12f
            setTextColor(android.graphics.Color.WHITE)
            setBackgroundColor(0xFFFF6F00.toInt())
            setPadding(dp(16), dp(8), dp(16), dp(8))
            visibility = View.GONE
        }
        root.addView(tvOfflineBanner)

        // Filter bar wrapped in HorizontalScrollView for scrollability
        val scrollFilter = HorizontalScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
            isHorizontalScrollBarEnabled = false
            setBackgroundColor(0xFF1E1E1E.toInt())
        }
        
        filterGroup = RadioGroup(this).apply {
            orientation = RadioGroup.HORIZONTAL
            setPadding(dp(8), dp(4), dp(8), dp(4))
        }
        
        listOf(
            "All" to null, 
            "🚓 Police" to SafePlaceType.POLICE_STATION,
            "🏥 Hospital" to SafePlaceType.HOSPITAL, 
            "🏠 Shelter" to SafePlaceType.SHELTER,
            "🚒 Fire" to SafePlaceType.FIRE_STATION,
            "🏡 Home" to SafePlaceType.TRUSTED_HOME
        ).forEach { (label, type) ->
            val rb = RadioButton(this).apply {
                text = label
                setTextColor(android.graphics.Color.WHITE)
                buttonDrawable = null // Hide default radio circle
                setBackgroundResource(android.R.drawable.btn_default) // Give it a button look
                setPadding(dp(16), dp(8), dp(16), dp(8))
                tag = type
                if (type == null) isChecked = true
                setOnClickListener { 
                    activeFilter = type
                    renderList() 
                }
            }
            filterGroup.addView(rb)
        }
        scrollFilter.addView(filterGroup)
        root.addView(scrollFilter)

        // Status text
        tvStatus = TextView(this).apply {
            text = "Detecting your location…"
            textSize = 13f
            setTextColor(0xFFAAAAAA.toInt())
            setPadding(dp(16), dp(12), dp(16), dp(4))
        }
        root.addView(tvStatus)

        // Progress bar
        progressBar = ProgressBar(this).apply {
            visibility = View.VISIBLE
        }
        root.addView(progressBar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).also { it.gravity = android.view.Gravity.CENTER_HORIZONTAL })

        // Map Fragment Container (Main Wrapper)
        val mapContainer = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(260)
            )
        }
        root.addView(mapContainer)

        // Actual container for the MapFragment
        val mapFragmentContainer = FrameLayout(this).apply {
            id = View.generateViewId()
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        mapContainer.addView(mapFragmentContainer)

        // Search Bar Overlay (Must be added after mapFragmentContainer to be on top)
        val searchCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundResource(android.R.drawable.editbox_dropdown_light_frame) // Rounded white background
            setPadding(dp(12), dp(2), dp(12), dp(2))
            val lp = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, dp(48)
            ).apply { setMargins(dp(16), dp(16), dp(68), 0) }
            layoutParams = lp
            elevation = dp(4).toFloat()
        }
        val etSearch = EditText(this).apply {
            hint = "🔍 Search area (e.g. Ongole)..."
            textSize = 14f
            background = null
            setTextColor(android.graphics.Color.BLACK)
            setHintTextColor(android.graphics.Color.GRAY)
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    performSearch(text.toString())
                    true
                } else false
            }
        }
        searchCard.addView(etSearch, LinearLayout.LayoutParams(0, -1, 1f))
        mapContainer.addView(searchCard)

        // Layers Selection Button (Must be added after mapFragmentContainer)
        val btnLayers = ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_menu_mapmode)
            setBackgroundResource(android.R.drawable.editbox_dropdown_light_frame)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            val lp = FrameLayout.LayoutParams(dp(48), dp(48)).apply {
                gravity = Gravity.TOP or Gravity.END
                setMargins(0, dp(16), dp(10), 0)
            }
            layoutParams = lp
            elevation = dp(4).toFloat()
            setOnClickListener { view ->
                // Use a light theme wrapper to ensure text is visible (black text on light background)
                val wrapper = android.view.ContextThemeWrapper(this@NearbyPlacesActivity, android.R.style.Theme_DeviceDefault_Light)
                val popup = PopupMenu(wrapper, view)
                popup.menu.add("Standard Map")
                popup.menu.add("Satellite View")
                popup.menu.add("Terrain View")
                popup.setOnMenuItemClickListener { item ->
                    googleMap?.mapType = when (item.title) {
                        "Satellite View" -> GoogleMap.MAP_TYPE_HYBRID
                        "Terrain View" -> GoogleMap.MAP_TYPE_TERRAIN
                        else -> GoogleMap.MAP_TYPE_NORMAL
                    }
                    true
                }
                popup.show()
            }
        }
        mapContainer.addView(btnLayers)

        // Initialize Map
        mapFragment = SupportMapFragment.newInstance()
        supportFragmentManager.beginTransaction()
            .replace(mapFragmentContainer.id, mapFragment!!)
            .commit()
        mapFragment!!.getMapAsync(this)

        // RecyclerView
        recyclerView = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@NearbyPlacesActivity)
        }
        root.addView(recyclerView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        return root
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    // ──────────────────────────────────────────────────────────────────────────
    // Location & data
    // ──────────────────────────────────────────────────────────────────────────

    private fun fetchLocationAndLoad() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED) return

        val cts = CancellationTokenSource()
        fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
            .addOnSuccessListener { location ->
                location?.let {
                    currentLat = it.latitude
                    currentLng = it.longitude
                    tvStatus.text = "📍 Location found – loading safe places…"
                    
                    // Attempt to find city name to enable predefined presets
                    CoroutineScope(Dispatchers.IO).launch {
                        try {
                            val geocoder = Geocoder(this@NearbyPlacesActivity)
                            val addresses = geocoder.getFromLocation(currentLat, currentLng, 1)
                            if (!addresses.isNullOrEmpty()) {
                                lastSearchedCity = addresses[0].locality ?: addresses[0].subAdminArea
                            }
                        } catch (e: Exception) {}
                        withContext(Dispatchers.Main) { 
                            loadSafePlaces() 
                        }
                    }

                    // Center map on user immediately
                    googleMap?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(currentLat, currentLng), 14f))
                } ?: run {
                    tvStatus.text = "⚠️ Location unavailable"
                    progressBar.visibility = View.GONE
                    loadFromCache()
                }
            }
            .addOnFailureListener {
                tvStatus.text = "⚠️ Location error – showing cached data"
                progressBar.visibility = View.GONE
                loadFromCache()
            }
    }

    private fun loadSafePlaces() {
        val isOnline = NetworkAwareSmsService.isInternetAvailable(this)
        if (!isOnline) {
            tvOfflineBanner.visibility = View.VISIBLE
            loadFromCache()
            return
        }

        val delta = 0.05 // ~5 km bounding box
        db.collection(com.project.safety.utils.Constants.COLLECTION_SAFE_PLACES)
            .whereGreaterThanOrEqualTo("latitude", currentLat - delta)
            .whereLessThanOrEqualTo("latitude", currentLat + delta)
            .get()
            .addOnSuccessListener { snapshot ->
                progressBar.visibility = View.GONE
                val places = snapshot.toObjects(SafePlace::class.java)
                    .map { it.copy(distanceMeters = distanceTo(it.latitude, it.longitude)) }
                    .sortedBy { it.distanceMeters }

                if (places.isEmpty()) {
                    // Try to find predefined places for the searched city first
                    val city = lastSearchedCity ?: ""
                    val presets = com.project.safety.utils.SafePlacePresets.getPredefinedPlacesForCity(city)
                    
                    if (presets.isNotEmpty()) {
                        allPlaces.clear()
                        allPlaces.addAll(presets.map { it.copy(distanceMeters = distanceTo(it.latitude, it.longitude)) })
                        tvStatus.text = "📍 Found ${presets.size} safe places in $city"
                    } else {
                        // Generate local demo places near the searched location if none exist in Firestore
                        // This ensures the app always shows results for ANY city searched
                        val localMocks = generateLocalDemoPlaces(currentLat, currentLng)
                        allPlaces.clear()
                        allPlaces.addAll(localMocks)
                        tvStatus.text = "Showing nearby safe places (Demo Data)"
                    }
                } else {
                    allPlaces.clear()
                    allPlaces.addAll(places)
                    tvStatus.text = "Found ${places.size} safe place(s) nearby"
                    // Refresh cache
                    OfflineCacheManager.cacheSafePlaces(this, places)
                }
                renderList()
            }
            .addOnFailureListener {
                progressBar.visibility = View.GONE
                loadFromCache()
            }
    }

    private fun loadFromCache() {
        val cached = OfflineCacheManager.getCachedSafePlaces(this)
            .map { it.copy(distanceMeters = distanceTo(it.latitude, it.longitude)) }
            .sortedBy { it.distanceMeters }

        progressBar.visibility = View.GONE
        tvOfflineBanner.visibility = View.VISIBLE

        if (cached.isEmpty()) {
            allPlaces.addAll(builtInDemoPlaces())
            tvStatus.text = "📦 Showing built-in demo safe places"
        } else {
            allPlaces.addAll(cached)
            tvStatus.text = "📦 ${cached.size} place(s) from offline cache"
        }
        renderList()
    }

    private fun renderList() {
        val filtered = if (activeFilter == null) allPlaces
        else allPlaces.filter { it.type == activeFilter }
        recyclerView.adapter = SafePlacesAdapter(filtered) { place -> navigateTo(place) }
        
        updateMapMarkers(filtered)
    }

    override fun onMapReady(map: GoogleMap) {
        this.googleMap = map
        map.uiSettings.isZoomControlsEnabled = true
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) 
            == PackageManager.PERMISSION_GRANTED) {
            map.isMyLocationEnabled = true
        }

        // Marker interactions
        map.setOnMarkerClickListener { marker ->
            map.animateCamera(CameraUpdateFactory.newLatLng(marker.position))
            marker.showInfoWindow()
            
            // Scroll list to this place
            val filtered = if (activeFilter == null) allPlaces 
                           else allPlaces.filter { it.type == activeFilter }
            val index = filtered.indexOfFirst { it.locationName == marker.title }
            if (index != -1) {
                recyclerView.scrollToPosition(index)
                (recyclerView.layoutManager as? LinearLayoutManager)?.scrollToPositionWithOffset(index, 0)
            }
            true
        }

        map.setOnInfoWindowClickListener { marker ->
            // Find the matching place to trigger details/navigation
            val place = allPlaces.find { it.locationName == marker.title }
            place?.let { navigateTo(it) }
        }
        
        if (currentLat != 0.0) {
            val userLoc = LatLng(currentLat, currentLng)
            map.moveCamera(CameraUpdateFactory.newLatLngZoom(userLoc, 15f))
        }
    }

    private fun performSearch(query: String) {
        if (query.isEmpty()) return
        progressBar.visibility = View.VISIBLE
        tvStatus.text = "Searching for '$query'..."
        
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val geocoder = Geocoder(this@NearbyPlacesActivity)
                val addresses = geocoder.getFromLocationName(query, 1)
                withContext(Dispatchers.Main) {
                    progressBar.visibility = View.GONE
                    if (!addresses.isNullOrEmpty()) {
                        val addr = addresses[0]
                        
                        // Update current coordinates to the searched location
                        // This allows nearby places logic to find places around the search result
                        currentLat = addr.latitude
                        currentLng = addr.longitude
                        
                        val loc = LatLng(addr.latitude, addr.longitude)
                        googleMap?.animateCamera(CameraUpdateFactory.newLatLngZoom(loc, 15f))
                        
                        val locationSummary = addr.locality ?: addr.subAdminArea ?: addr.adminArea ?: "Selected Location"
                        lastSearchedCity = locationSummary
                        tvStatus.text = "📍 Results for $locationSummary"
                        
                        // Reload safe places based on new coordinates
                        loadSafePlaces()
                        
                    } else {
                        Toast.makeText(this@NearbyPlacesActivity, "Location not found: $query", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    progressBar.visibility = View.GONE
                    Toast.makeText(this@NearbyPlacesActivity, "Search error: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun updateMapMarkers(places: List<SafePlace>) {
        val map = googleMap ?: return
        map.clear()
        
        places.forEach { place ->
            val markerColor = when(place.type) {
                SafePlaceType.POLICE_STATION -> BitmapDescriptorFactory.HUE_AZURE
                SafePlaceType.HOSPITAL -> BitmapDescriptorFactory.HUE_RED
                else -> BitmapDescriptorFactory.HUE_ORANGE
            }
            
            map.addMarker(MarkerOptions()
                .position(LatLng(place.latitude, place.longitude))
                .title(place.locationName)
                .snippet(place.type.label)
                .icon(BitmapDescriptorFactory.defaultMarker(markerColor))
            )
        }
        
        if (places.isNotEmpty()) {
            val builder = LatLngBounds.Builder()
            places.forEach { builder.include(LatLng(it.latitude, it.longitude)) }
            
            // If user location is known, include it in the bounds to show relative distance
            if (currentLat != 0.0) builder.include(LatLng(currentLat, currentLng))
            
            val bounds = builder.build()
            val padding = dp(60) // offset from edges of the map in pixels
            
            if (places.size == 1) {
                map.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(places[0].latitude, places[0].longitude), 15f))
            } else {
                map.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, padding))
            }
        }
    }

    // ──────────────────────────────────────────────────────────────────────────
    // Navigation
    // ──────────────────────────────────────────────────────────────────────────

    private fun navigateTo(place: SafePlace) {
        val uri = Uri.parse("google.navigation:q=${place.latitude},${place.longitude}")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage("com.google.android.apps.maps")
        }
        if (intent.resolveActivity(packageManager) != null) {
            startActivity(intent)
        } else {
            // Fallback: browser
            startActivity(Intent(Intent.ACTION_VIEW,
                Uri.parse("https://maps.google.com/?q=${place.latitude},${place.longitude}")))
        }
    }

    // ──────────────────────────────────────────────────────────────────────────
    // Demo / fallback data (Hyderabad, India)
    // ──────────────────────────────────────────────────────────────────────────

    /**
     * Generates a set of mock safe places around a specific coordinate.
     * Use this for demonstration purposes when the database is empty for a newly searched city.
     */
    private fun generateLocalDemoPlaces(lat: Double, lng: Double): List<SafePlace> {
        return listOf(
            SafePlace("m1", "Regional Police Station", lat + 0.005, lng + 0.005, SafePlaceType.POLICE_STATION, 200.0, "Near Searched Area", "100"),
            SafePlace("m2", "Civil Hospital", lat - 0.005, lng + 0.008, SafePlaceType.HOSPITAL, 200.0, "City Center", "102"),
            SafePlace("m3", "Women's Safety Shelter", lat + 0.008, lng - 0.002, SafePlaceType.SHELTER, 200.0, "Main Road", "181"),
            SafePlace("m4", "Police Patrol Unit", lat - 0.003, lng - 0.006, SafePlaceType.POLICE_STATION, 200.0, "Suburban Area", "100"),
            SafePlace("m5", "Metro Medical Center", lat + 0.010, lng + 0.010, SafePlaceType.HOSPITAL, 200.0, "Metro Plaza", "102"),
            SafePlace("m6", "Traffic Police Booth", lat + 0.002, lng - 0.008, SafePlaceType.POLICE_STATION, 200.0, "Junction 12", "100"),
            SafePlace("m7", "Emergency Clinic", lat - 0.010, lng + 0.002, SafePlaceType.HOSPITAL, 200.0, "Old Town", "102")
        ).map { it.copy(distanceMeters = distanceTo(it.latitude, it.longitude)) }
    }

    private fun builtInDemoPlaces() = generateLocalDemoPlaces(currentLat, currentLng)

    // ──────────────────────────────────────────────────────────────────────────
    // Helpers
    // ──────────────────────────────────────────────────────────────────────────

    private fun distanceTo(lat: Double, lng: Double): Double {
        val r = FloatArray(1)
        Location.distanceBetween(currentLat, currentLng, lat, lng, r)
        return r[0].toDouble()
    }

    private fun setupFilterButtons() { /* wired via lambda in buildLayout */ }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == LOCATION_PERM_CODE &&
            grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            fetchLocationAndLoad()
        } else {
            tvStatus.text = "Location permission denied – showing cached data"
            loadFromCache()
        }
    }
}

// ──────────────────────────────────────────────────────────────────────────────
// RecyclerView Adapter
// ──────────────────────────────────────────────────────────────────────────────

class SafePlacesAdapter(
    private val places: List<SafePlace>,
    private val onNavigate: (SafePlace) -> Unit
) : RecyclerView.Adapter<SafePlacesAdapter.VH>() {

    inner class VH(val root: LinearLayout) : RecyclerView.ViewHolder(root) {
        val emoji:    TextView  = root.getChildAt(0) as TextView
        val name:     TextView  = root.getChildAt(1) as TextView
        val dist:     TextView  = root.getChildAt(2) as TextView
        val address:  TextView  = root.getChildAt(3) as TextView
        
        // Buttons are inside btnRow (child 4)
        private val btnRow: LinearLayout = root.getChildAt(4) as LinearLayout
        val btnNav:   Button    = btnRow.getChildAt(0) as Button
        val btnCall:  Button    = btnRow.getChildAt(1) as Button
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val ctx = parent.context
        val dp: (Int) -> Int = { (it * ctx.resources.displayMetrics.density).toInt() }

        // Card-like row
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            setBackgroundColor(0xFF1E1E1E.toInt())
            val lp = RecyclerView.LayoutParams(
                RecyclerView.LayoutParams.MATCH_PARENT,
                RecyclerView.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(8), dp(6), dp(8), dp(6)) }
            layoutParams = lp
        }

        val emojiTv  = TextView(ctx).apply { textSize = 28f }
        val nameTv   = TextView(ctx).apply { textSize = 15f; setTextColor(android.graphics.Color.WHITE);
            typeface = android.graphics.Typeface.DEFAULT_BOLD }
        val distTv   = TextView(ctx).apply { textSize = 12f; setTextColor(0xFF8BC34A.toInt()) }
        val addrTv   = TextView(ctx).apply { textSize = 12f; setTextColor(0xFFAAAAAA.toInt()) }

        val btnRow   = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, 0)
        }
        val btnNav   = Button(ctx).apply {
            text = "🧭 Navigate"
            setBackgroundColor(0xFF8B0000.toInt())
            setTextColor(android.graphics.Color.WHITE)
            textSize = 12f
        }
        val btnCall  = Button(ctx).apply {
            text = "📞 Call"
            setBackgroundColor(0xFF2E7D32.toInt())
            setTextColor(android.graphics.Color.WHITE)
            textSize = 12f
        }
        btnRow.addView(btnNav,  LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        btnRow.addView(btnCall, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            .also { it.setMargins(dp(8), 0, 0, 0) })

        card.addView(emojiTv)
        card.addView(nameTv)
        card.addView(distTv)
        card.addView(addrTv)
        card.addView(btnRow)

        return VH(card)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val place = places[position]
        holder.emoji.text   = place.type.emoji
        holder.name.text    = place.locationName
        holder.dist.text    = formatDistance(place.distanceMeters)
        holder.address.text = place.address.ifEmpty { "Address not available" }
        holder.btnNav.setOnClickListener { onNavigate(place) }
        holder.btnCall.setOnClickListener {
            if (place.phoneNumber.isNotEmpty()) {
                val intent = Intent(Intent.ACTION_DIAL,
                    Uri.parse("tel:${place.phoneNumber}"))
                holder.root.context.startActivity(intent)
            } else {
                Toast.makeText(holder.root.context,
                    "No phone number available", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun getItemCount() = places.size

    private fun formatDistance(meters: Double): String = when {
        meters < 1000 -> "📍 ${meters.toInt()} m away"
        else          -> "📍 ${"%.1f".format(meters / 1000)} km away"
    }
}
