package com.project.safety.activities

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.OnMapReadyCallback
import com.google.android.gms.maps.SupportMapFragment
import com.google.android.gms.maps.model.*
import com.project.safety.R
import com.project.safety.databinding.ActivitySafeNavigationBinding
import com.project.safety.models.SafeRoute
import com.project.safety.services.SafeRouteService
import com.project.safety.utils.Constants
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SafeNavigationActivity : AppCompatActivity(), OnMapReadyCallback {
    private lateinit var binding: ActivitySafeNavigationBinding
    private lateinit var mMap: GoogleMap
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var safeRouteService: SafeRouteService
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySafeNavigationBinding.inflate(layoutInflater)
        setContentView(binding.root)
        
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        safeRouteService = SafeRouteService(this)
        
        val mapFragment = supportFragmentManager.findFragmentById(R.id.map) as SupportMapFragment
        mapFragment.getMapAsync(this)
        
        setupClickListeners()
    }
    
    override fun onMapReady(googleMap: GoogleMap) {
        mMap = googleMap
        
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) 
            == PackageManager.PERMISSION_GRANTED) {
            mMap.isMyLocationEnabled = true
            mMap.uiSettings.isMyLocationButtonEnabled = true
        }
        
        // Load safe route if passed from intent
        val startLat = intent.getDoubleExtra("start_lat", 0.0)
        val startLng = intent.getDoubleExtra("start_lng", 0.0)
        val destLat = intent.getDoubleExtra("dest_lat", 0.0)
        val destLng = intent.getDoubleExtra("dest_lng", 0.0)
        
        if (startLat != 0.0 && startLng != 0.0 && destLat != 0.0 && destLng != 0.0) {
            calculateAndDisplayRoute(LatLng(startLat, startLng), LatLng(destLat, destLng))
        }
    }
    
    private fun setupClickListeners() {
        binding.btnTakeMeToSafety.setOnClickListener {
            findNearestSafePlace()
        }
        
        binding.btnOfflineMode.setOnClickListener {
            toggleOfflineMode()
        }
    }
    
    private fun calculateAndDisplayRoute(start: LatLng, destination: LatLng) {
        CoroutineScope(Dispatchers.Main).launch {
            try {
                val safeRoute = safeRouteService.calculateSafeRoute(start, destination)
                displaySafeRoute(safeRoute)
                
                // Move camera to fit the route
                val boundsBuilder = LatLngBounds.builder()
                safeRoute.routePoints.forEach { point ->
                    boundsBuilder.include(LatLng(point.latitude, point.longitude))
                }
                val bounds = boundsBuilder.build()
                
                val padding = 150 // offset from edges of the map in pixels
                val cu = CameraUpdateFactory.newLatLngBounds(bounds, padding)
                mMap.animateCamera(cu)
            } catch (e: Exception) {
                Toast.makeText(this@SafeNavigationActivity, "Error calculating route: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }
    
    private fun displaySafeRoute(safeRoute: SafeRoute) {
        // Clear previous route
        mMap.clear()
        
        // Draw route polyline with color based on safety score
        val polylineOptions = PolylineOptions()
        safeRoute.routePoints.forEach { point ->
            polylineOptions.add(LatLng(point.latitude, point.longitude))
        }
        
        val color = when {
            safeRoute.safetyScore >= 7.0 -> Color.GREEN
            safeRoute.safetyScore >= 4.0 -> Color.YELLOW
            else -> Color.RED
        }
        
        polylineOptions
            .color(color)
            .width(12f)
            .geodesic(true)
        
        mMap.addPolyline(polylineOptions)
        
        // Add markers for safety features along the route
        safeRoute.routePoints.forEach { point ->
            point.features.forEach { feature ->
                val markerOptions = MarkerOptions()
                    .position(LatLng(point.latitude, point.longitude))
                    .title(feature.name)
                    .icon(BitmapDescriptorFactory.defaultMarker(getFeatureColor(feature.type)))
                
                mMap.addMarker(markerOptions)
            }
        }
        
        // Update UI with route information
        binding.tvRouteInfo.text = """
            🛡️ Safety Score: ${String.format("%.1f", safeRoute.safetyScore)}/10.0
            ⏱️ Estimated Time: ${formatDuration(safeRoute.estimatedTime)}
            📏 Distance: ${String.format("%.2f", safeRoute.distance / 1000)} km
        """.trimIndent()
    }
    
    private fun getFeatureColor(featureType: com.project.safety.models.SafetyFeature.FeatureType): Float {
        return when (featureType) {
            com.project.safety.models.SafetyFeature.FeatureType.POLICE_STATION -> BitmapDescriptorFactory.HUE_BLUE
            com.project.safety.models.SafetyFeature.FeatureType.HOSPITAL -> BitmapDescriptorFactory.HUE_RED
            com.project.safety.models.SafetyFeature.FeatureType.PHARMACY -> BitmapDescriptorFactory.HUE_CYAN
            com.project.safety.models.SafetyFeature.FeatureType.WELL_LIT_AREA -> BitmapDescriptorFactory.HUE_YELLOW
            com.project.safety.models.SafetyFeature.FeatureType.SAFE_HAVEN -> BitmapDescriptorFactory.HUE_GREEN
            else -> BitmapDescriptorFactory.HUE_ORANGE
        }
    }
    
    private fun formatDuration(seconds: Long): String {
        val hours = seconds / 3600
        val minutes = (seconds % 3600) / 60
        return if (hours > 0) {
            "${hours}h ${minutes}m"
        } else {
            "${minutes}m"
        }
    }
    
    private fun findNearestSafePlace() {
        // Find nearest safe place based on user's current location
        // This could be police station, hospital, pharmacy, etc.
        CoroutineScope(Dispatchers.Main).launch {
            fusedLocationClient.lastLocation.addOnSuccessListener { location ->
                location?.let {
                    // Find nearest safe place and navigate there
                    val safePlaces = findNearbySafePlaces(LatLng(it.latitude, it.longitude))
                    if (safePlaces.isNotEmpty()) {
                        val nearest = safePlaces[0] // Assuming sorted by distance
                        calculateAndDisplayRoute(LatLng(it.latitude, it.longitude), nearest.location)
                    } else {
                        Toast.makeText(this@SafeNavigationActivity, "No safe places found nearby", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }
    
    private fun findNearbySafePlaces(currentLocation: LatLng): List<SafePlace> {
        // This would query Firestore for nearby safe places
        return emptyList() // Implementation depends on your safe places database
    }
    
    private fun toggleOfflineMode() {
        // Toggle between online and offline navigation
        val isOffline = !binding.btnOfflineMode.isSelected
        binding.btnOfflineMode.isSelected = isOffline
        
        if (isOffline) {
            binding.btnOfflineMode.text = "📶 OFFLINE MODE ACTIVE"
            binding.btnOfflineMode.setBackgroundColor(Color.parseColor("#FF6B35"))
            Toast.makeText(this, "Switched to offline mode. Using cached maps.", Toast.LENGTH_SHORT).show()
        } else {
            binding.btnOfflineMode.text = "🌐 ONLINE MODE"
            binding.btnOfflineMode.setBackgroundColor(Color.parseColor("#4CAF50"))
            Toast.makeText(this, "Switched to online mode. Loading live data.", Toast.LENGTH_SHORT).show()
        }
    }
}

data class SafePlace(
    val name: String,
    val location: LatLng,
    val type: com.project.safety.models.SafetyFeature.FeatureType,
    val distance: Double
)