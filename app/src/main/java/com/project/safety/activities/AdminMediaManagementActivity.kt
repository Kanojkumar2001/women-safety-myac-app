package com.project.safety.activities

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import com.project.safety.databinding.ActivityAdminMediaManagementBinding
import com.project.safety.models.MediaFile
import com.project.safety.utils.Constants
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class AdminMediaManagementActivity : AppCompatActivity() {
    private lateinit var binding: ActivityAdminMediaManagementBinding
    private lateinit var db: FirebaseFirestore
    private lateinit var storage: FirebaseStorage
    private val mediaFiles = mutableListOf<MediaFile>()
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAdminMediaManagementBinding.inflate(layoutInflater)
        setContentView(binding.root)
        
        db = FirebaseFirestore.getInstance()
        storage = FirebaseStorage.getInstance()
        
        setupRecyclerView()
        loadMediaFiles()
        setupClickListeners()
    }
    
    private fun setupRecyclerView() {
        binding.recyclerViewMediaFiles.apply {
            layoutManager = LinearLayoutManager(this@AdminMediaManagementActivity)
            // We would need to create an adapter here, but for now we'll just use the basic setup
        }
    }
    
    private fun loadMediaFiles() {
        binding.progressBar.visibility = View.VISIBLE
        
        CoroutineScope(Dispatchers.Main).launch {
            try {
                val snapshot = db.collection(Constants.COLLECTION_MEDIA_FILES)
                    .orderBy("uploadedAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
                    .get()
                    .await()

                
                mediaFiles.clear()
                mediaFiles.addAll(snapshot.toObjects(MediaFile::class.java))
                
                binding.progressBar.visibility = View.GONE
                
                if (mediaFiles.isEmpty()) {
                    binding.tvNoMediaFiles.visibility = View.VISIBLE
                } else {
                    binding.tvNoMediaFiles.visibility = View.GONE
                }
            } catch (e: Exception) {
                binding.progressBar.visibility = View.GONE
                android.util.Log.e("AdminMediaMgmt", "Error loading media files: ${e.message}")
            }
        }
    }
    
    private fun showMediaDetails(mediaFile: MediaFile) {
        // Show detailed view of media file with options to approve/reject
        // This would typically be a dialog or new activity
    }
    
    private fun setupClickListeners() {
        binding.btnRefresh.setOnClickListener {
            loadMediaFiles()
        }
    }
}