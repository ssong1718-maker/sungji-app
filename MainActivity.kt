package com.example.naejido

import android.Manifest
import android.app.AlertDialog
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.Gravity
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.naver.maps.geometry.LatLng
import com.naver.maps.map.*
import com.naver.maps.map.overlay.Marker
import java.util.UUID

class MainActivity : AppCompatActivity(), OnMapReadyCallback {
    private lateinit var mapView: MapView
    private var naverMap: NaverMap? = null
    private val places = mutableListOf<Place>()
    private var currentLat: Double? = null
    private var currentLon: Double? = null
    private val radiusKm = 3.0
    private val fused by lazy { LocationServices.getFusedLocationProviderClient(this) }
    private val prefs by lazy { getSharedPreferences("sungji_prefs", Context.MODE_PRIVATE) }
    private lateinit var status: TextView

    private val locationPermission = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grant ->
        if (grant[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grant[Manifest.permission.ACCESS_COARSE_LOCATION] == true) {
            locateMe()
        } else {
            status.text = "GPS 권한 필요"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        loadPlaces()

        val root = FrameLayout(this)
        mapView = MapView(this)
        mapView.onCreate(savedInstanceState)
        mapView.getMapAsync(this)
        root.addView(mapView, FrameLayout.LayoutParams(-1, -1))

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
            setBackgroundColor(0xEEFFFFFF.toInt())
        }
        status = TextView(this).apply {
            text = "성지앱 · 반경 3km GPS 검색"
            textSize = 14f
        }
        panel.addView(status)

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun addBtn(label: String, onClick: () -> Unit) {
            row.addView(
                Button(this).apply {
                    text = label
                    setOnClickListener { onClick() }
                },
                LinearLayout.LayoutParams(0, -2, 1f)
            )
        }
        addBtn("내 위치(3km)") { requestOrLocate() }
        addBtn("성지 추가") { showEditDialog(null) }
        addBtn("전체 목록") { showAllPlacesDialog() }
        panel.addView(row)

        root.addView(panel, FrameLayout.LayoutParams(-1, -2).apply { gravity = Gravity.TOP })
        setContentView(root)
    }

    private fun loadPlaces() {
        val saved = prefs.getString("places_json", null)
        places.clear()
        if (saved.isNullOrBlank()) {
            places.addAll(Place.defaultPlaces())
            savePlaces()
        } else {
            places.addAll(Place.decodeList(saved))
        }
    }

    private fun savePlaces() {
        prefs.edit().putString("places_json", Place.encodeList(places)).apply()
    }

    override fun onMapReady(map: NaverMap) {
        naverMap = map
        map.uiSettings.isLocationButtonEnabled = false
        map.moveCamera(CameraUpdate.scrollTo(LatLng(37.53231, 127.15199)))
        refreshMarkers()
    }

    private fun requestOrLocate() {
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (fine == PackageManager.PERMISSION_GRANTED || coarse == PackageManager.PERMISSION_GRANTED) {
            locateMe()
        } else {
            locationPermission.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }
    }

    @Suppress("MissingPermission")
    private fun locateMe() {
        fused.lastLocation.addOnSuccessListener { loc ->
            if (loc != null) {
                applyLocation(loc.latitude, loc.longitude)
            } else {
                fused.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, CancellationTokenSource().token)
                    .addOnSuccessListener { fresh ->
                        if (fresh != null) applyLocation(fresh.latitude, fresh.longitude)
                        else status.text = "현재 위치 확인 실패"
                    }
            }
        }
    }

    private fun applyLocation(lat: Double, lon: Double) {
        currentLat = lat
        currentLon = lon
        naverMap?.locationTrackingMode = LocationTrackingMode.Follow
        naverMap?.moveCamera(CameraUpdate.scrollTo(LatLng(lat, lon)))
        refreshMarkers()
    }

    private fun refreshMarkers() {
        val map = naverMap ?: return
        map.overlays.filterIsInstance<Marker>().forEach { it.map = null }
        val lat = currentLat
        val lon = currentLon
        val visible = if (lat != null && lon != null) {
            places.filter { distanceKm(lat, lon, it.latitude, it.longitude) <= radiusKm }
                .sortedBy { distanceKm(lat, lon, it.latitude, it.longitude) }
        } else {
            places
        }

        visible.forEach { place ->
            Marker().apply {
                position = LatLng(place.latitude, place.longitude)
                captionText = place.name
                this.map = map
                setOnClickListener {
                    showPlaceDetail(place)
                    true
                }
            }
        }

        status.text = if (lat != null && lon != null) {
            "반경 3km 내 ${visible.size}곳 (등록 ${places.size}곳)"
        } else {
            "GPS 미확인 · 등록 성지 ${places.size}곳"
        }
    }

    private fun showPlaceDetail(place: Place) {
        val lat = currentLat
        val lon = currentLon
        val distText = if (lat != null && lon != null) {
            "
거리: ${"%.2f".format(distanceKm(lat, lon, place.latitude, place.longitude))}km"
        } else ""
        val body = place.content.ifBlank { "(작성된 내용 없음)" }
        AlertDialog.Builder(this)
            .setTitle(place.name)
            .setMessage("${place.address}$distText

$body")
            .setPositiveButton("내용/정보 수정") { _, _ -> showEditDialog(place) }
            .setNegativeButton("닫기", null)
            .show()
    }

    private fun showAllPlacesDialog() {
        val labels = places.map { p ->
            val d = if (currentLat != null && currentLon != null) {
                " (${"%.1f".format(distanceKm(currentLat!!, currentLon!!, p.latitude, p.longitude))}km)"
            } else ""
            "${p.name}$d"
        }.toTypedArray()

        AlertDialog.Builder(this)
            .setTitle("등록된 성지 (${places.size}곳)")
            .setItems(labels) { _, which -> showPlaceDetail(places[which]) }
            .setPositiveButton("닫기", null)
            .show()
    }

    private fun showEditDialog(existing: Place?) {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 16, 32, 16)
        }
        val etName = EditText(this).apply { hint = "이름"; setText(existing?.name ?: "") }
        val etAddress = EditText(this).apply { hint = "주소"; setText(existing?.address ?: "") }
        val etLat = EditText(this).apply {
            hint = "위도 (예: 37.53231)"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or
                android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL or
                android.text.InputType.TYPE_NUMBER_FLAG_SIGNED
            setText(existing?.latitude?.toString() ?: (currentLat?.toString() ?: ""))
        }
        val etLon = EditText(this).apply {
            hint = "경도 (예: 127.15199)"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or
                android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL or
                android.text.InputType.TYPE_NUMBER_FLAG_SIGNED
            setText(existing?.longitude?.toString() ?: (currentLon?.toString() ?: ""))
        }
        val etContent = EditText(this).apply {
            hint = "직접 작성할 내용"
            minLines = 3
            setText(existing?.content ?: "")
        }

        listOf(etName, etAddress, etLat, etLon, etContent).forEach { layout.addView(it) }

        val builder = AlertDialog.Builder(this)
            .setTitle(if (existing == null) "성지 추가" else "성지 수정")
            .setView(layout)
            .setPositiveButton("저장") { _, _ ->
                val name = etName.text.toString().trim()
                val lat = etLat.text.toString().trim().toDoubleOrNull()
                val lon = etLon.text.toString().trim().toDoubleOrNull()
                if (name.isEmpty() || lat == null || lon == null) {
                    Toast.makeText(this, "이름, 위도, 경도를 확인하세요.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val updated = Place(
                    id = existing?.id ?: UUID.randomUUID().toString(),
                    name = name,
                    address = etAddress.text.toString().trim(),
                    latitude = lat,
                    longitude = lon,
                    content = etContent.text.toString()
                )
                if (existing == null) {
                    places.add(updated)
                } else {
                    val idx = places.indexOfFirst { it.id == existing.id }
                    if (idx >= 0) places[idx] = updated
                }
                savePlaces()
                refreshMarkers()
            }
            .setNegativeButton("취소", null)

        if (existing != null) {
            builder.setNeutralButton("삭제") { _, _ ->
                places.removeAll { it.id == existing.id }
                savePlaces()
                refreshMarkers()
            }
        }
        builder.show()
    }

    override fun onStart() { super.onStart(); mapView.onStart() }
    override fun onResume() { super.onResume(); mapView.onResume() }
    override fun onPause() { mapView.onPause(); super.onPause() }
    override fun onStop() { mapView.onStop(); super.onStop() }
    override fun onDestroy() { mapView.onDestroy(); super.onDestroy() }
    override fun onLowMemory() { super.onLowMemory(); mapView.onLowMemory() }
}
