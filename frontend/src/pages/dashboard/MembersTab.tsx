import * as React from "react";
import { groupsApi } from "../../api/groups";
import { getErrorMessage } from "../../api/getErrorMessage";
import type { GroupResponse, GroupRole } from "../../types";
import { Button } from "../../components/ui/Button";
import { Toast } from "../../components/ui/Toast";

interface MembersTabProps {
  groupId: number;
  currentUserId: number;
  userRole: GroupRole;
  onLeaveGroup: () => void;
}

const MembersTab: React.FC<MembersTabProps> = ({
  groupId,
  currentUserId,
  userRole,
  onLeaveGroup,
}) => {
  const [group, setGroup] = React.useState<GroupResponse | null>(null);
  const [groupVersion, setGroupVersion] = React.useState(0);
  const [loadedRequestKey, setLoadedRequestKey] = React.useState<string | null>(null);
  const requestKey = `${groupId}:${groupVersion}`;
  const loading = loadedRequestKey !== requestKey;
  const [toast, setToast] = React.useState<{
    message: string;
    type: "error" | "success";
  } | null>(null);

  React.useEffect(() => {
    let active = true;
    groupsApi
      .get(groupId)
      .then((data) => {
        if (!active) return;
        setGroup(data);
        setLoadedRequestKey(requestKey);
      })
      .catch((error: unknown) => {
        if (active) {
          setToast({ message: getErrorMessage(error), type: "error" });
          setLoadedRequestKey(requestKey);
        }
      });
    return () => {
      active = false;
    };
  }, [groupId, requestKey]);

  const leaveGroup = async () => {
    if (!window.confirm("Leave this group? Your balance must be settled first.")) {
      return;
    }
    try {
      await groupsApi.leave(groupId);
      onLeaveGroup();
    } catch (error: unknown) {
      setToast({ message: getErrorMessage(error), type: "error" });
    }
  };

  const removeMember = async (userId: number, name: string) => {
    if (!window.confirm(`Remove ${name} from this group?`)) return;
    try {
      await groupsApi.removeMember(groupId, userId);
      setToast({ message: `${name} removed from the group.`, type: "success" });
      setGroupVersion((version) => version + 1);
    } catch (error: unknown) {
      setToast({ message: getErrorMessage(error), type: "error" });
    }
  };

  const promoteMember = async (userId: number, name: string) => {
    if (!window.confirm(`Make ${name} an admin?`)) return;
    try {
      await groupsApi.updateMemberRole(groupId, userId, "ADMIN");
      setToast({ message: `${name} is now an admin.`, type: "success" });
      setGroupVersion((version) => version + 1);
    } catch (error: unknown) {
      setToast({ message: getErrorMessage(error), type: "error" });
    }
  };

  return (
    <div className="space-y-6">
      {toast && (
        <Toast
          message={toast.message}
          type={toast.type}
          onClose={() => setToast(null)}
        />
      )}
      <div className="flex items-center justify-between gap-3">
        <div>
          <h2 className="text-xl font-bold text-brand">Members</h2>
          <p className="mt-1 text-sm text-muted">
            Membership changes require a settled balance.
          </p>
        </div>
        <Button
          variant="destructive"
          onClick={() => void leaveGroup()}
          disabled={loading}
        >
          Leave group
        </Button>
      </div>
      <div className="divide-y divide-border rounded-2xl border border-border bg-surface shadow-card">
        {loading ? (
          <p className="p-8 text-center text-muted">Loading members...</p>
        ) : !group?.members?.length ? (
          <p className="p-8 text-center text-muted">No members found.</p>
        ) : (
          group.members.map((member) => (
            <div
              key={member.userId}
              className="flex flex-wrap items-center justify-between gap-3 p-5"
            >
              <div>
                <p className="font-medium text-brand">
                  {member.name}
                  {member.userId === currentUserId ? " (you)" : ""}
                </p>
                <p className="mt-1 text-xs text-muted">
                  Joined {new Date(member.joinedAt).toLocaleDateString()}
                </p>
              </div>
              <div className="flex items-center gap-2">
                <span className="rounded-full bg-slate-100 px-2.5 py-1 text-xs font-semibold text-brand">
                  {member.role}
                </span>
                {userRole === "ADMIN" && member.role !== "ADMIN" && (
                  <>
                    <Button
                      variant="outline"
                      size="sm"
                      onClick={() => void promoteMember(member.userId, member.name)}
                    >
                      Make admin
                    </Button>
                    <Button
                      variant="destructive"
                      size="sm"
                      onClick={() => void removeMember(member.userId, member.name)}
                    >
                      Remove
                    </Button>
                  </>
                )}
              </div>
            </div>
          ))
        )}
      </div>
    </div>
  );
};

export { MembersTab };
