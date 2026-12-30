package com.pirate.treasuremap

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource

class MainActivity : AppCompatActivity() {

    private lateinit var mapView: PirateMapView
    private lateinit var statusText: TextView
    private lateinit var btnStartHunt: Button
    private lateinit var btnReset: Button

    private var nfcAdapter: NfcAdapter? = null
    private lateinit var fusedLocationClient: FusedLocationProviderClient

    private var treasureLat: Double? = null
    private var treasureLon: Double? = null
    private var startLat: Double? = null
    private var startLon: Double? = null
    private var tagIdHex: String? = null

    private var pendingAction: (() -> Unit)? = null

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            pendingAction?.invoke()
        } else {
            Toast.makeText(this, "Locatietoestemming is nodig om het punt te zetten.", Toast.LENGTH_LONG).show()
        }
        pendingAction = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        mapView = findViewById(R.id.pirateMapView)
        statusText = findViewById(R.id.statusText)
        btnStartHunt = findViewById(R.id.btnStartHunt)
        btnReset = findViewById(R.id.btnReset)

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        nfcAdapter = NfcAdapter.getDefaultAdapter(this)

        if (nfcAdapter == null) {
            statusText.text = "Let op: dit toestel heeft geen NFC-sensor."
        }

        loadSavedState()
        refreshMap()

        btnStartHunt.setOnClickListener {
            if (treasureLat == null || treasureLon == null) {
                Toast.makeText(this, "Scan eerst een NFC-tag om de schat te verstoppen!", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            requestSingleLocation { lat, lon ->
                startLat = lat
                startLon = lon
                saveState()
                refreshMap()
                statusText.text = "Startpunt vastgelegd! Zoek het rode kruis (geen live locatie)."
            }
        }

        btnReset.setOnClickListener {
            treasureLat = null
            treasureLon = null
            startLat = null
            startLon = null
            tagIdHex = null
            saveState()
            refreshMap()
            statusText.text = "Kaart gewist. Scan een NFC-tag om de schat opnieuw te plaatsen."
        }

        handleNfcIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        val adapter = nfcAdapter ?: return
        val intent = Intent(this, javaClass).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_MUTABLE
        } else {
            0
        }
        val pendingIntent = PendingIntent.getActivity(this, 0, intent, flags)
        adapter.enableForegroundDispatch(this, pendingIntent, null, null)
    }

    override fun onPause() {
        super.onPause()
        nfcAdapter?.disableForegroundDispatch(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleNfcIntent(intent)
    }

    private fun handleNfcIntent(intent: Intent?) {
        val action = intent?.action ?: return
        if (action == NfcAdapter.ACTION_TAG_DISCOVERED ||
            action == NfcAdapter.ACTION_TECH_DISCOVERED ||
            action == NfcAdapter.ACTION_NDEF_DISCOVERED
        ) {
            val tag: Tag? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(NfcAdapter.EXTRA_TAG, Tag::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(NfcAdapter.EXTRA_TAG)
            }

            val id = tag?.id?.joinToString("") { "%02X".format(it) } ?: "ONBEKEND"
            tagIdHex = id
            statusText.text = "NFC-tag ($id) gescand! Schatlocatie vastleggen..."

            requestSingleLocation { lat, lon ->
                treasureLat = lat
                treasureLon = lon
                // Reset oud startpunt bij een nieuwe schat
                startLat = null
                startLon = null
                saveState()
                refreshMap()
                statusText.text = "Schat ($id) gemarkeerd! Druk op 'Start Treasure Hunt' op je startpunt."
                Toast.makeText(this, "Schat geplaatst op de kaart!", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun requestSingleLocation(onSuccess: (Double, Double) -> Unit) {
        val fineGranted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (!fineGranted && !coarseGranted) {
            pendingAction = { fetchOneShotLocation(onSuccess) }
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
            return
        }
        fetchOneShotLocation(onSuccess)
    }

    @SuppressLint("MissingPermission")
    private fun fetchOneShotLocation(onSuccess: (Double, Double) -> Unit) {
        val cts = CancellationTokenSource()
        fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
            .addOnSuccessListener { location ->
                if (location != null) {
                    onSuccess(location.latitude, location.longitude)
                } else {
                    fusedLocationClient.lastLocation.addOnSuccessListener { last ->
                        if (last != null) {
                            onSuccess(last.latitude, last.longitude)
                        } else {
                            Toast.makeText(this, "Kon geen GPS-locatie vinden. Zet GPS aan!", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
            .addOnFailureListener {
                Toast.makeText(this, "Fout bij ophalen locatie: ${it.message}", Toast.LENGTH_LONG).show()
            }
    }

    private fun refreshMap() {
        mapView.updatePoints(treasureLat, treasureLon, startLat, startLon, tagIdHex)
    }

    private fun saveState() {
        val prefs = getSharedPreferences("pirate_map_prefs", Context.MODE_PRIVATE)
        prefs.edit().apply {
            treasureLat?.let { putString("tLat", it.toString()) } ?: remove("tLat")
            treasureLon?.let { putString("tLon", it.toString()) } ?: remove("tLon")
            startLat?.let { putString("sLat", it.toString()) } ?: remove("sLat")
            startLon?.let { putString("sLon", it.toString()) } ?: remove("sLon")
            tagIdHex?.let { putString("tagId", it) } ?: remove("tagId")
            apply()
        }
    }

    private fun loadSavedState() {
        val prefs = getSharedPreferences("pirate_map_prefs", Context.MODE_PRIVATE)
        treasureLat = prefs.getString("tLat", null)?.toDoubleOrNull()
        treasureLon = prefs.getString("tLon", null)?.toDoubleOrNull()
        startLat = prefs.getString("sLat", null)?.toDoubleOrNull()
        startLon = prefs.getString("sLon", null)?.toDoubleOrNull()
        tagIdHex = prefs.getString("tagId", null)
    }
}
