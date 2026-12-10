package com.smoothmoves.app.ui.theme

import androidx.annotation.DrawableRes
import com.smoothmoves.app.R
import com.smoothmoves.app.domain.model.SpaceIcon

object SmoothMovesIcons {
    @DrawableRes val Home: Int = R.drawable.ic_home
    @DrawableRes val Box: Int = R.drawable.ic_box
    @DrawableRes val QrScanner: Int = R.drawable.ic_qr_scanner
    @DrawableRes val Checklist: Int = R.drawable.ic_checklist
    @DrawableRes val Wallet: Int = R.drawable.ic_wallet

    @DrawableRes val Account: Int = R.drawable.ic_account
    @DrawableRes val ArrowBack: Int = R.drawable.ic_arrow_back
    @DrawableRes val Close: Int = R.drawable.ic_close
    @DrawableRes val MoreVert: Int = R.drawable.ic_more_vert

    @DrawableRes val Label: Int = R.drawable.ic_label
    @DrawableRes val Truck: Int = R.drawable.ic_truck
    @DrawableRes val CheckCircle: Int = R.drawable.ic_check_circle
    @DrawableRes val Warning: Int = R.drawable.ic_warning
    @DrawableRes val Error: Int = R.drawable.ic_error

    @DrawableRes val Sync: Int = R.drawable.ic_sync
    @DrawableRes val CloudOff: Int = R.drawable.ic_cloud_off
    @DrawableRes val CloudDone: Int = R.drawable.ic_cloud_done

    @DrawableRes val Person: Int = R.drawable.ic_person
    @DrawableRes val Room: Int = R.drawable.ic_room
    @DrawableRes val Calendar: Int = R.drawable.ic_calendar
    @DrawableRes val Edit: Int = R.drawable.ic_edit
    @DrawableRes val Delete: Int = R.drawable.ic_delete
    @DrawableRes val Undo: Int = R.drawable.ic_undo
    @DrawableRes val Share: Int = R.drawable.ic_share
    @DrawableRes val Copy: Int = R.drawable.ic_copy
    @DrawableRes val Add: Int = R.drawable.ic_add
    @DrawableRes val Search: Int = R.drawable.ic_search
    @DrawableRes val Filter: Int = R.drawable.ic_filter
    @DrawableRes val Settings: Int = R.drawable.ic_settings
    @DrawableRes val Flashlight: Int = R.drawable.ic_flashlight
    @DrawableRes val Lock: Int = R.drawable.ic_lock
    @DrawableRes val GoogleLogo: Int = R.drawable.ic_google_logo
    @DrawableRes val Visibility: Int = R.drawable.ic_visibility
    @DrawableRes val VisibilityOff: Int = R.drawable.ic_visibility_off
    @DrawableRes val Camera: Int = R.drawable.ic_camera
    @DrawableRes val Unloaded: Int = R.drawable.ic_unloaded

    @DrawableRes val SpaceKitchen: Int = R.drawable.ic_space_kitchen
    @DrawableRes val SpaceLivingRoom: Int = R.drawable.ic_space_living_room
    @DrawableRes val SpaceBedroom: Int = R.drawable.ic_space_bedroom
    @DrawableRes val SpaceBathroom: Int = R.drawable.ic_space_bathroom
    @DrawableRes val SpaceGarage: Int = R.drawable.ic_space_garage
    @DrawableRes val SpaceBasement: Int = R.drawable.ic_space_basement
    @DrawableRes val SpaceDiningRoom: Int = R.drawable.ic_space_dining_room
    @DrawableRes val SpaceOffice: Int = R.drawable.ic_space_office
    @DrawableRes val SpaceLaundry: Int = R.drawable.ic_space_laundry
    @DrawableRes val SpaceCloset: Int = R.drawable.ic_space_closet
    @DrawableRes val SpaceAttic: Int = R.drawable.ic_space_attic
    @DrawableRes val SpacePatio: Int = R.drawable.ic_space_patio
    @DrawableRes val SpaceNursery: Int = R.drawable.ic_space_nursery
    @DrawableRes val SpaceGym: Int = R.drawable.ic_space_gym
    @DrawableRes val SpaceStorage: Int = R.drawable.ic_space_storage

    @DrawableRes
    fun forSpaceIcon(iconKey: String?): Int = forSpaceIcon(SpaceIcon.fromStorage(iconKey))

    @DrawableRes
    fun forSpaceIcon(icon: SpaceIcon): Int = when (icon) {
        SpaceIcon.KITCHEN -> SpaceKitchen
        SpaceIcon.LIVING_ROOM -> SpaceLivingRoom
        SpaceIcon.BEDROOM -> SpaceBedroom
        SpaceIcon.BATHROOM -> SpaceBathroom
        SpaceIcon.GARAGE -> SpaceGarage
        SpaceIcon.BASEMENT -> SpaceBasement
        SpaceIcon.DINING_ROOM -> SpaceDiningRoom
        SpaceIcon.OFFICE -> SpaceOffice
        SpaceIcon.LAUNDRY -> SpaceLaundry
        SpaceIcon.CLOSET -> SpaceCloset
        SpaceIcon.ATTIC -> SpaceAttic
        SpaceIcon.PATIO -> SpacePatio
        SpaceIcon.NURSERY -> SpaceNursery
        SpaceIcon.GYM -> SpaceGym
        SpaceIcon.STORAGE -> SpaceStorage
        SpaceIcon.OTHER_ROOM -> Room
    }

    val allIcons: List<Int> = listOf(
        Home,
        Box,
        QrScanner,
        Checklist,
        Wallet,
        Account,
        ArrowBack,
        Close,
        MoreVert,
        Label,
        Truck,
        CheckCircle,
        Warning,
        Error,
        Sync,
        CloudOff,
        CloudDone,
        Person,
        Room,
        Calendar,
        Edit,
        Delete,
        Undo,
        Share,
        Copy,
        Add,
        Search,
        Filter,
        Settings,
        Flashlight,
        Lock,
        GoogleLogo,
        Visibility,
        VisibilityOff,
        Camera,
        Unloaded,
        SpaceKitchen,
        SpaceLivingRoom,
        SpaceBedroom,
        SpaceBathroom,
        SpaceGarage,
        SpaceBasement,
        SpaceDiningRoom,
        SpaceOffice,
        SpaceLaundry,
        SpaceCloset,
        SpaceAttic,
        SpacePatio,
        SpaceNursery,
        SpaceGym,
        SpaceStorage,
    )
}
