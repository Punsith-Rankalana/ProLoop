export default function RoleBadge({ role }) {
  const labels = { STUDENT: 'Student', FREELANCER: 'Freelancer', COMPANY: 'Company' }
  return (
    <span className={`role-badge role-badge--${role}`}>
      {labels[role] ?? role}
    </span>
  )
}
