import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import AdminCabinets from './AdminCabinets.jsx'
import Workspace from './Workspace.jsx'

createRoot(document.getElementById('root')).render(<StrictMode><Workspace page="cabinets"><AdminCabinets /></Workspace></StrictMode>)
