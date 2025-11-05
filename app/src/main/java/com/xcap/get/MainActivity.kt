package com.xcap.get

// Standard Android Imports
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.util.Log
import android.widget.Toast
import android.widget.Button
import android.widget.EditText
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope

// Networking and Coroutines
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request

class MainActivity : AppCompatActivity() {

    // Initialize OkHttpClient once for efficiency
    private val client = OkHttpClient()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Link the layout file (activity_main.xml)
        setContentView(R.layout.activity_main) 

        // 1. Setup the listener for manual link input (UI elements)
        setupManualDownload()
        
        // 2. Handle shared links (Automatic functionality)
        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /**
     * Sets up the click listener for the manual download button.
     */
    private fun setupManualDownload() {
        // Get references to the views defined in activity_main.xml
        val editTextUrl: EditText = findViewById(R.id.editTextUrl)
        val buttonDownload: Button = findViewById(R.id.buttonDownload)

        buttonDownload.setOnClickListener {
            val url = editTextUrl.text.toString().trim()
            
            if (url.isEmpty()) {
                Toast.makeText(this, "Please paste an X link.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            
            // Validate the URL format before proceeding
            if (url.contains("x.com") || url.contains("twitter.com")) {
                extractAndDownloadMedia(url)
            } else {
                Toast.makeText(this, "The URL does not look like a valid X link.", Toast.LENGTH_LONG).show()
            }
        }
    }

    /**
     * Handles incoming Intents, typically from the system Share menu.
     */
    private fun handleIntent(intent: Intent?) {
        if (intent == null) return

        // Extract the shared URL from the intent data
        val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT) ?: intent.dataString

        // Check if the link contains X/Twitter domain
        if (sharedText != null && (sharedText.contains("x.com") || sharedText.contains("twitter.com"))) {
            Toast.makeText(this, "Processing X Link via Share menu...", Toast.LENGTH_SHORT).show()
            extractAndDownloadMedia(sharedText)
        }
    }

    /**
     * Executes the network request to scrape the X post URL for the direct media link.
     */
    private fun extractAndDownloadMedia(postUrl: String) {
        // Run the network operation in a coroutine on the IO dispatcher
        lifecycleScope.launch(Dispatchers.IO) {
            
            // NOTE: Renamed function to reflect ability to scrape both videos and images
            val mediaResult = scrapeMediaUrl(postUrl)

            // Switch back to the Main thread to update the UI and start download
            launch(Dispatchers.Main) {
                if (mediaResult != null) {
                    val (directUrl, fileExtension) = mediaResult
                    Toast.makeText(this@MainActivity, "Media URL Found! ($fileExtension)", Toast.LENGTH_LONG).show()
                    
                    val fileName = "xcap_media_${System.currentTimeMillis()}.$fileExtension"
                    downloadMedia(this@MainActivity, directUrl, fileName)
                } else {
                    Toast.makeText(this@MainActivity, "No downloadable media found or extraction failed.", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
    
    /**
     * Performs web scraping to find the direct MP4 or Image link.
     * @return Pair of (Direct URL, File Extension) or null if not found.
     */
    private fun scrapeMediaUrl(postUrl: String): Pair<String, String>? {
        try {
            // CRITICAL FIX: Add a User-Agent header to mimic a real web browser
            val request = Request.Builder()
                .url(postUrl)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/91.0.4472.124 Safari/537.36")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.e("XcapGet", "HTTP Error: ${response.code}")
                    return null
                }
                
                val body = response.body?.string() ?: return null
                
                // --- 1. Attempt to find VIDEO link (Highest Quality MP4) ---
                // Looks for "https://video.twimg.com/ext_tw_video/..."
                val videoRegex = Regex("video\\/mp4\".*?src=\"(https:\\/\\/video\\.twimg\\.com\\/ext_tw_video\\/.*?\\.mp4)\"")
                val videoMatch = videoRegex.find(body)
                
                if (videoMatch != null) {
                    Log.d("XcapGet", "Found Video URL.")
                    // Extract the URL and clean up HTML-encoded ampersands
                    val url = videoMatch.groups[1]?.value?.replace("&amp;", "&") ?: return null
                    return Pair(url, "mp4")
                }
                
                // --- 2. If no video, attempt to find IMAGE link ---
                // Looks for the meta property og:image, which usually points to the image URL.
                val imageRegex = Regex("meta property=\"og:image\".*?content=\"(https:\\/\\/pbs\\.twimg\\.com\\/media\\/.*?)\"")
                val imageMatch = imageRegex.find(body)
                
                if (imageMatch != null) {
                    Log.d("XcapGet", "Found Image URL.")
                    val imageUrl = imageMatch.groups[1]?.value ?: return null
                    
                    // Append "?format=jpg&name=orig" to get the highest resolution original image file
                    val directImageUrl = "$imageUrl?format=jpg&name=orig"
                    return Pair(directImageUrl, "jpg")
                }
                
                return null // Media not found
            }
        } catch (e: Exception) {
            Log.e("XcapGet", "Scraping failed: ", e)
            return null
        }
    }

    /**
     * Starts the download using Android's built-in DownloadManager.
     */
    private fun downloadMedia(context: Context, mediaUrl: String, fileName: String) {
        val downloadManager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager

        val request = DownloadManager.Request(Uri.parse(mediaUrl))
            .setTitle(fileName)
            .setDescription("Downloading X media...")
            // Show the download notification
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setAllowedOverMetered(true)
            .setDestinationInExternalPublicDir(
                // Saves to the device's public Downloads/XcapGet folder
                Environment.DIRECTORY_DOWNLOADS, 
                "XcapGet/$fileName" 
            )

        downloadManager.enqueue(request)
        Toast.makeText(context, "Download Started to Downloads/XcapGet!", Toast.LENGTH_LONG).show()
    }
}
