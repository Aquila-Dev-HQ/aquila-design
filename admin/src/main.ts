// The entry of this module's admin bundle. The admin app loads the built script with a <script> tag before it starts its
// router, and hands over window.AquilaAdmin (see ../plugin-api.d.ts). It loads it only while the Design screen is
// switched on.
import DesignScreen from './DesignScreen.vue'

window.AquilaAdmin.registerScreen({ path: 'design', label: 'Design', icon: 'i-lucide-palette', component: DesignScreen })
