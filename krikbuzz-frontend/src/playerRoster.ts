export type RosterPlayer = {
  id: number; name: string; country?: string | null; dateOfBirth?: string | null
  battingStyle?: string | null; bowlingStyle?: string | null; role?: string | null; imageUrl?: string | null
}

export const playerRoleLabel = (role?: string | null) => role
  ? role.toLowerCase().replaceAll('_', ' ').replace(/^./, (letter) => letter.toUpperCase()) : 'Role not set'
