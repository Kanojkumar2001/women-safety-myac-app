package com.project.safety.fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.OnMapReadyCallback
import com.google.android.gms.maps.SupportMapFragment
import com.google.android.gms.maps.model.*
import com.google.maps.android.heatmaps.HeatmapTileProvider
import com.project.safety.R
import com.project.safety.models.IncidentReport
import com.project.safety.models.RiskLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class IncidentMapFragment : Fragment(), OnMapReadyCallback {
    private lateinit var mMap: GoogleMap
    private val incidents = mutableListOf<IncidentReport>()
    
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        return inflater.inflate(R.layout.fragment_incident_map, container, false)
    }
    
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val mapFragment = childFragmentManager.findFragmentById(R.id.map) as SupportMapFragment
        mapFragment.getMapAsync(this)
    }
    
    override fun onMapReady(googleMap: GoogleMap) {
        mMap = googleMap
        loadIncidents()
    }
    
    private fun loadIncidents() {
        CoroutineScope(Dispatchers.Main).launch {
            // Load incidents from Firestore
            // Add markers to map based on risk level
            addIncidentMarkers()
        }
    }
    
    private fun addIncidentMarkers() {
        incidents.forEach { incident ->
            val markerOptions = MarkerOptions()
                .position(LatLng(incident.latitude, incident.longitude))
                .title(incident.type)
                .snippet(incident.description)
            
            // Set color based on risk level/severity
            val color = when (incident.severity) {
                IncidentReport.Severity.LOW -> BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_GREEN)
                IncidentReport.Severity.MEDIUM -> BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_YELLOW)
                IncidentReport.Severity.HIGH -> BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_ORANGE)
                IncidentReport.Severity.CRITICAL -> BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_RED)
            }
            
            markerOptions.icon(color)
            mMap.addMarker(markerOptions)
        }
    }
    
    private fun addHeatMapLayer() {
        // Create heat map based on incident density
        val list = incidents.map { LatLng(it.latitude, it.longitude) }
        val heatMapLayer = com.google.maps.android.heatmaps.HeatmapTileProvider.Builder()
            .data(list)
            .build()
        
        val tileOverlay = mMap.addTileOverlay(TileOverlayOptions().tileProvider(heatMapLayer))
    }
}