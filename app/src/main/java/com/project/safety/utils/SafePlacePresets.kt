package com.project.safety.utils

import com.project.safety.models.SafePlace
import com.project.safety.models.SafePlaceType

/**
 * Hardcoded safe places for various cities as requested by the user.
 * These act as a fallback and detailed data source for specific cities.
 */
object SafePlacePresets {

    fun getPredefinedPlacesForCity(cityName: String): List<SafePlace> {
        val normalizedCity = cityName.lowercase().trim()
        
        return when {
            normalizedCity.contains("vijayawada") -> getVijayawadaPlaces()
            normalizedCity.contains("eluru") -> getEluruPlaces()
            normalizedCity.contains("bhimavaram") || normalizedCity.contains("bheemavaram") -> getBhimavaramPlaces()
            normalizedCity.contains("nellore") -> getNellorePlaces()
            normalizedCity.contains("tirupati") || normalizedCity.contains("tirupathi") -> getTirupatiPlaces()
            normalizedCity.contains("hyderabad") -> getHyderabadPlaces()
            normalizedCity.contains("tadepalli") || normalizedCity.contains("tadepalligudem") -> getTadepalligudemPlaces()
            normalizedCity.contains("rajahmundry") -> getRajahmundryPlaces()
            normalizedCity.contains("vizag") || normalizedCity.contains("visakhapatnam") -> getVizagPlaces()
            normalizedCity.contains("kakinada") -> getKakinadaPlaces()
            normalizedCity.contains("ongole") -> getOngolePlaces()
            else -> emptyList()
        }
    }

    private fun getVijayawadaPlaces(): List<SafePlace> {
        val baseLat = 16.5062
        val baseLng = 80.6480
        return listOf(
            SafePlace("vj1", "Machavaram Police Station", 16.5173, 80.6558, SafePlaceType.POLICE_STATION, address = "A.S. Rama Rao Road Behind Loyola College Gunadala, Machavaram, Vijayawada, Andhra Pradesh 520008"),
            SafePlace("vj2", "2 Town Police Station", 16.5186, 80.6083, SafePlaceType.POLICE_STATION, address = "vagu centre, KT Rd, Kothapet, Islampet, Vijayawada, Andhra Pradesh 520001"),
            SafePlace("vj3", "Nunna Police Station", 16.5615, 80.6420, SafePlaceType.POLICE_STATION, address = "Fire Station, 77-46-18 Nunna Road Near Prakash Nagar, Kandrika, Payakapuram, Payikapuram, Andhra Pradesh 520015"),
            SafePlace("vj4", "Bhavanipuram Police Station", 16.5255, 80.5975, SafePlaceType.POLICE_STATION, address = "Water Tank Rd, Block 14, New Housing Board Colony, Bhavanipuram, APHB Colony, Vijayawada, Andhra Pradesh 520012"),
            SafePlace("vj5", "Unity Hospitals", 16.5115, 80.6285, SafePlaceType.HOSPITAL, address = "29-5-7, Cherukupalli vari St, Governor Peta, Vijayawada, Andhra Pradesh 520002"),
            SafePlace("vj6", "Aster Ramesh Hospitals", 16.5025, 80.6415, SafePlaceType.HOSPITAL, address = "MG Rd, Opposite Indira Gandhi Municipal Stadium, Labbipet, Vijayawada, Andhra Pradesh 520010"),
            SafePlace("vj7", "Manipal Hospital", 16.4885, 80.6245, SafePlaceType.HOSPITAL, address = "12-570, near Kanakadurga Varadhi, Tadepalle, Vijayawada, Tadepalle, Andhra Pradesh 522501"),
            SafePlace("vj8", "Sentini City Hospital", 16.5145, 80.6335, SafePlaceType.HOSPITAL, address = "D.No. 29-13-15, Kaleswararao Rd, near Badri Apartments, Suryaraopet, Vijayawada, Andhra Pradesh 520002"),
            SafePlace("vj9", "Kamineni Hospitals", 16.4825, 80.6785, SafePlaceType.HOSPITAL, address = "100 Feet New Autonagar Road, Tadigadapa, Poranki, Vijayawada, Andhra Pradesh 521137")
        )
    }

    private fun getEluruPlaces(): List<SafePlace> {
        val baseLat = 16.7107
        val baseLng = 81.1035
        return listOf(
            SafePlace("el1", "Eluru One Town Police Station", 16.7125, 81.1025, SafePlaceType.POLICE_STATION, address = "Southen Street, Paidichintapadu, Eluru, Andhra Pradesh 534001"),
            SafePlace("el2", "Eluru Rural Circle Inspector", 16.7115, 81.1015, SafePlaceType.POLICE_STATION, address = "Southen Street, Paidichintapadu, Eluru, Andhra Pradesh 534001"),
            SafePlace("el3", "3 Town Police Station", 16.7235, 81.0945, SafePlaceType.POLICE_STATION, address = "St Xavier's School Rd, Santhi Nagar, Eluru, Andhra Pradesh 534007"),
            SafePlace("el4", "2 Town Police Station", 16.7185, 81.1125, SafePlaceType.POLICE_STATION, address = "Narasimharao Pet, Eluru, Andhra Pradesh 534006"),
            SafePlace("el5", "Eluru hospital", 16.7145, 81.1045, SafePlaceType.HOSPITAL, address = "Near Shop No 9, Balusuvari Street, Eluru, Andhra Pradesh 534002"),
            SafePlace("el6", "Andhra Hospitals Eluru", 16.7155, 81.1055, SafePlaceType.HOSPITAL, address = "No 23A, Bendapudi Vari St, Ramachandra Rao Pet, Eluru, Andhra Pradesh 534002"),
            SafePlace("el7", "District Hospital - Eluru", 16.7195, 81.1155, SafePlaceType.HOSPITAL, address = "Islampet, Eluru, Andhra Pradesh 534006"),
            SafePlace("el8", "Aayush Hospitals", 16.7215, 81.1215, SafePlaceType.HOSPITAL, address = "Ashok Nagar, Eluru, Andhra Pradesh 534002")
        )
    }

    private fun getBhimavaramPlaces(): List<SafePlace> {
        val baseLat = 16.5449
        val baseLng = 81.5212
        return listOf(
            SafePlace("bh1", "2 town Police Station", 16.5425, 81.5225, SafePlaceType.POLICE_STATION, address = "13-1-214, PP Rd, Balusumoodi, Bhimavaram, Andhra Pradesh 534202"),
            SafePlace("bh2", "OneTown Police Station", 16.5415, 81.5215, SafePlaceType.POLICE_STATION, address = "Gandhinagar, Bhimavaram, Andhra Pradesh 534201"),
            SafePlace("bh3", "Bhimavaram Hospitals (Main Branch)", 16.5515, 81.5315, SafePlaceType.HOSPITAL, address = "Opposite SRKR Engineering College, J P Road, Chinamiram, Bhimavaram, Andhra Pradesh 534204", phoneNumber = "+918816221111"),
            SafePlace("bh4", "Omega Bhimavaram Hospitals", 16.5525, 81.5325, SafePlaceType.HOSPITAL, address = "D.No. 7-32/2, J.P. Road, Bhimavaram, West Godavari District, Andhra Pradesh 534204"),
            SafePlace("bh5", "Pallavi Hospitals", 16.5435, 81.5235, SafePlaceType.HOSPITAL, address = "Balusumudi, Bhimavaram, Andhra Pradesh 534202"),
            SafePlace("bh6", "Government Hospital", 16.5475, 81.5175, SafePlaceType.HOSPITAL, address = "Near Old LIC Office Road, Somavaram, Bhimavaram")
        )
    }

    private fun getNellorePlaces(): List<SafePlace> {
        val baseLat = 14.4426
        val baseLng = 79.9865
        return listOf(
            SafePlace("ne1", "Town Police station", 14.4485, 79.9845, SafePlaceType.POLICE_STATION, address = "pedda bazaar, one Town, VRC Centre, Nellore, Andhra Pradesh 524001"),
            SafePlace("ne2", "Nellore Rural Police Station", 14.4415, 79.9765, SafePlaceType.POLICE_STATION, address = "49, Railway Feeders Rd, Kapatipalem, Santhapet, Nellore, Andhra Pradesh 524001"),
            SafePlace("ne3", "DISHA POLICE STATION NELLORE", 14.4515, 79.9915, SafePlaceType.POLICE_STATION, address = "beside Ac Subba Reddy hospital, Nellore, Andhra Pradesh 524004"),
            SafePlace("ne4", "Nellore Hospital - GVK Trust", 14.4445, 79.9885, SafePlaceType.HOSPITAL, address = "Aravinda Nagar Rd, Somasekara Puram, Nellore, Andhra Pradesh 524003"),
            SafePlace("ne5", "Apollo Specialty Hospitals", 14.4325, 79.9825, SafePlaceType.HOSPITAL, address = "16/111, 1133, Muthukur Rd, Pinakini Avenue, Ramji Nagar, Nellore, Andhra Pradesh 524003"),
            SafePlace("ne6", "Medicover Hospitals", 14.4215, 79.9715, SafePlaceType.HOSPITAL, address = "NH-5, Chinthareddypalem Cross road, Alahari Nagar, Nellore, Andhra Pradesh 524003"),
            SafePlace("ne7", "Enel Hospitals", 14.4375, 79.9935, SafePlaceType.HOSPITAL, address = "24/7/231, opposite PVR kalyana mandapam, Magunta Layout, Nellore, Andhra Pradesh 524003")
        )
    }

    private fun getTirupatiPlaces(): List<SafePlace> {
        val baseLat = 13.6288
        val baseLng = 79.4192
        return listOf(
            SafePlace("tp1", "Tirupati East Police Station", 13.6255, 79.4215, SafePlaceType.POLICE_STATION, address = "Tirupati Rd, Neat RTC Bus Stand, Tata Nagar, Tirupati, Andhra Pradesh 517501"),
            SafePlace("tp2", "Alipiri Police Station", 13.6415, 79.4085, SafePlaceType.POLICE_STATION, address = "Tirumala Bypass Rd, Near Prakasam Park, Srinivasa Nagar, Tirupati, Andhra Pradesh 517507"),
            SafePlace("tp3", "Tiruchanoor Police Station", 13.6125, 79.4445, SafePlaceType.POLICE_STATION, address = "Neeraada Mandapam, Tiruchanoor Rd, Tiruchanur, Andhra Pradesh 517503"),
            SafePlace("tp4", "Aster Narayanadri Hospital", 13.6215, 79.4355, SafePlaceType.HOSPITAL, address = "National Highway 71, Renigunta Rd, SV Auto Nagar, Daminedu, Andhra Pradesh 517506"),
            SafePlace("tp5", "Russh Multi Speciality Hospital", 13.6285, 79.4185, SafePlaceType.HOSPITAL, address = "10-14-576/6, 1st St, Reddy & Reddy's Colony, Tirupati, Andhra Pradesh 517501"),
            SafePlace("tp6", "Sri Venkateswara Ruia Govt Hospital", 13.6455, 79.4055, SafePlaceType.HOSPITAL, address = "Alipiri Rd, Alipiri Gate, Tirupati, Andhra Pradesh 517507")
        )
    }

    private fun getHyderabadPlaces(): List<SafePlace> {
        val baseLat = 17.3850
        val baseLng = 78.4867
        return listOf(
            SafePlace("hyd1", "S.R.Nagar Traffic Police Station", 17.4435, 78.4485, SafePlaceType.POLICE_STATION, address = "7-1, 254, SR Nagar Main Rd, Sanjeeva Reddy Nagar, Hyderabad, Telangana 500016"),
            SafePlace("hyd2", "Banjara Hills Police Station", 17.4215, 78.4425, SafePlaceType.POLICE_STATION, address = "Rd Number 3, Green Valley, Banjara Hills, Hyderabad, Telangana 500034"),
            SafePlace("hyd3", "Telangana State Police Twin Towers", 17.4155, 78.4385, SafePlaceType.POLICE_STATION, address = "Command And Control Centre, Banjara Hills, Hyderabad, Telangana 500034"),
            SafePlace("hyd4", "Yashoda Hospitals Somajiguda", 17.4305, 78.4555, SafePlaceType.HOSPITAL, address = "Raj Bhavan Rd, Somajiguda, Hyderabad, Telangana 500082"),
            SafePlace("hyd5", "Apollo Hospitals Jubilee Hills", 17.4185, 78.4115, SafePlaceType.HOSPITAL, address = "Road No 72, Jubilee Hills, Hyderabad, Telangana 500033"),
            SafePlace("hyd6", "KIMS - Sunshine Hospitals", 17.4475, 78.4715, SafePlaceType.HOSPITAL, address = "Metro Pillar No. C1327, Begumpet, Hyderabad, Telangana 500003")
        )
    }

    private fun getTadepalligudemPlaces(): List<SafePlace> {
        val baseLat = 16.8335
        val baseLng = 81.5034
        return listOf(
            SafePlace("tdg1", "Tadepalligudem Town Police Station", 16.8325, 81.5025, SafePlaceType.POLICE_STATION, address = "KN Rd, Subbaraopet, Tadepalligudem, Andhra Pradesh 534101"),
            SafePlace("tdg2", "TRINITY HOSPITALS", 16.8455, 81.5185, SafePlaceType.HOSPITAL, address = "KN Road, Pedatadepalli, Bye-Pass Junction, Tadepalligudem, Andhra Pradesh 534102"),
            SafePlace("tdg3", "AVIDEEP MOTHER AND CHILDREN HOSPITAL", 16.8315, 81.5055, SafePlaceType.HOSPITAL, address = "Railway Station Rd, Tadepalligudem, Andhra Pradesh 534101"),
            SafePlace("tdg4", "Sri star hospital", 16.8345, 81.5015, SafePlaceType.HOSPITAL, address = "Ramarao Peta, Tadepalligudem, Andhra Pradesh 534101")
        )
    }

    private fun getRajahmundryPlaces(): List<SafePlace> {
        val baseLat = 17.0005
        val baseLng = 81.7778
        return listOf(
            SafePlace("rj1", "ONE TOWN POLICE STATION", 17.0015, 81.7755, SafePlaceType.POLICE_STATION, address = "Main Rd, Mangalavaripeta, Rajahmundry, Andhra Pradesh 533101"),
            SafePlace("rj2", "Women Police Station", 17.0035, 81.7785, SafePlaceType.POLICE_STATION, address = "Seshayya Metta, Rajahmundry, Andhra Pradesh 533104"),
            SafePlace("rj3", "Delta Hospitals", 17.0125, 81.7915, SafePlaceType.HOSPITAL, address = "Venkateswara Nagar, Rajahmundry, Andhra Pradesh 533103"),
            SafePlace("rj4", "KIMS Hospital", 17.0145, 81.7885, SafePlaceType.HOSPITAL, address = "Katari Gardens, Gandhipuram, Rajahmundry, Andhra Pradesh 533103"),
            SafePlace("rj5", "Universal Hospitals", 17.0085, 81.7815, SafePlaceType.HOSPITAL, address = "Gandhipuram, Rajahmundry, Andhra Pradesh 533101")
        )
    }

    private fun getVizagPlaces(): List<SafePlace> {
        val baseLat = 17.6868
        val baseLng = 83.2185
        return listOf(
            SafePlace("vz1", "Women Police Station", 17.7085, 83.2985, SafePlaceType.POLICE_STATION, address = "75 Feet Rd, Suryabagh, Visakhapatnam, Andhra Pradesh 530001"),
            SafePlace("vz2", "2 Town Police Station", 17.7125, 83.3015, SafePlaceType.POLICE_STATION, address = "Daba Gardens, Allipuram, Visakhapatnam, Andhra Pradesh 530020"),
            SafePlace("vz3", "Dwaraka Nagar Police Station", 17.7285, 83.3085, SafePlaceType.POLICE_STATION, address = "Seethammadara, Visakhapatnam, Andhra Pradesh 530013"),
            SafePlace("vz4", "Apollo Hospitals Ramnagar", 17.7185, 83.3115, SafePlaceType.HOSPITAL, address = "Waltair Main Rd, Ram Nagar, Visakhapatnam, Andhra Pradesh 530002"),
            SafePlace("vz5", "Medicover Hospitals", 17.7515, 83.3315, SafePlaceType.HOSPITAL, address = "MVP Colony, Visakhapatnam, Andhra Pradesh 530022"),
            SafePlace("vz6", "KIMS-ICON Hospital", 17.6985, 83.2115, SafePlaceType.HOSPITAL, address = "Sheela Nagar, Gajuvaka, Andhra Pradesh 530012")
        )
    }

    private fun getKakinadaPlaces(): List<SafePlace> {
        val baseLat = 16.9891
        val baseLng = 82.2475
        return listOf(
            SafePlace("kk1", "2 Town Police Station", 16.9825, 82.2385, SafePlaceType.POLICE_STATION, address = "National Highway 214, Surya Rao Peta, Kakinada, Andhra Pradesh 533001"),
            SafePlace("kk2", "One Town Police Station", 16.9855, 82.2415, SafePlaceType.POLICE_STATION, address = "Rangayyanaidu St, Kakinada, Andhra Pradesh 533001"),
            SafePlace("kk3", "Apollo Hospitals", 16.9815, 82.2395, SafePlaceType.HOSPITAL, address = "Main Rd, Surya Rao Peta, Kakinada, Andhra Pradesh 533001"),
            SafePlace("kk4", "Medicover Hospitals", 17.0015, 82.2515, SafePlaceType.HOSPITAL, address = "ADB Rd, Panasapadu, Andhra Pradesh 533005"),
            SafePlace("kk5", "INODAYA HOSPITALS", 16.9925, 82.2455, SafePlaceType.HOSPITAL, address = "Vidya Nagar, NFCL Road, Ramanayyapeta, Andhra Pradesh 533003")
        )
    }

    private fun getOngolePlaces(): List<SafePlace> {
        val baseLat = 15.5057
        val baseLng = 80.0499
        return listOf(
            SafePlace("on1", "Town Police Station", 15.5085, 80.0455, SafePlaceType.POLICE_STATION, address = "Trunk Road, Ongole, Andhra Pradesh 523001"),
            SafePlace("on2", "Taluka Police Station", 15.5025, 80.0515, SafePlaceType.POLICE_STATION, address = "Near RTC Bus Stand, Ongole, Andhra Pradesh 523002"),
            SafePlace("on3", "KIMS Hospital Ongole", 15.5125, 80.0585, SafePlaceType.HOSPITAL, address = "NH-5, Mukthinuthalapadu, Ongole, Andhra Pradesh 523002"),
            SafePlace("on4", "RIMS Government Hospital", 15.5055, 80.0385, SafePlaceType.HOSPITAL, address = "Bhagyanagar, Ongole, Andhra Pradesh 523001")
        )
    }
}
