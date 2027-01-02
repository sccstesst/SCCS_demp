import { createRoot } from 'react-dom/client'
import CabinetDemo from './CabinetDemo.jsx'
import Workspace from './Workspace.jsx'

createRoot(document.getElementById('root')).render(<Workspace page="hardware"><CabinetDemo /></Workspace>)
